package za.co.brightway.platform.publishing.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.publishing.dns.DnsTxtVerifier;
import za.co.brightway.platform.publishing.domain.Domain;
import za.co.brightway.platform.publishing.domain.DomainRenewal;
import za.co.brightway.platform.publishing.domain.DomainTransaction;
import za.co.brightway.platform.publishing.edge.EdgeDomainPort;
import za.co.brightway.platform.publishing.registrar.RegistrarPort;
import za.co.brightway.platform.publishing.repo.DomainRenewalRepository;
import za.co.brightway.platform.publishing.repo.DomainRepository;
import za.co.brightway.platform.publishing.repo.DomainTransactionRepository;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.site.service.SiteLookup;
import za.co.brightway.platform.site.service.SubdomainPolicy;
import za.co.brightway.platform.tenancy.service.TenantAccess;

@Service
public class DomainService {

    private static final Logger log = LoggerFactory.getLogger(DomainService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9 ()\\-]{9,20}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String TXT_PREFIX = "_brightway-verify.";
    private static final String TXT_VALUE_PREFIX = "brightway-verify=";
    static final Duration GIVE_UP_AFTER = Duration.ofDays(7);
    private static final Pattern LABEL = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");
    private static final Pattern TLD = Pattern.compile("^[a-z]{2,24}(\\.[a-z]{2,24})?$");
    /** Common South African extensions offered in "Find your domain", in the order shown. All prices are for year one, in rand. */
    private static final List<String> SUGGESTED_TLDS = List.of("co.za", "com", "org.za", "net.za", "web.za", "net", "org",
            "africa", "online", "store", "shop", "info", "biz");
    private static final ExecutorService SEARCH_POOL = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r, "domain-search");
        t.setDaemon(true);
        return t;
    });

    private final TenantAccess tenantAccess;
    private final SiteLookup sites;
    private final RegistrarPort registrar;
    private final DnsTxtVerifier dns;
    private final DomainRepository domains;
    private final DomainTransactionRepository transactions;
    private final DomainRenewalRepository renewals;
    private final AppProperties props;
    private final PurchasePayments purchasePayments;
    private final EdgeDomainPort edge;
    private final int markupPercent;
    private final String apexIp;

    public DomainService(TenantAccess tenantAccess, SiteLookup sites, RegistrarPort registrar,
                         DnsTxtVerifier dns, DomainRepository domains,
                         DomainTransactionRepository transactions, DomainRenewalRepository renewals,
                         AppProperties props, PurchasePayments purchasePayments, EdgeDomainPort edge,
                         @Value("${brightway.registrar.markup-percent:0}") int markupPercent,
                         @Value("${brightway.publishing.apex-ip:}") String apexIp) {
        this.tenantAccess = tenantAccess;
        this.sites = sites;
        this.registrar = registrar;
        this.dns = dns;
        this.domains = domains;
        this.transactions = transactions;
        this.renewals = renewals;
        this.props = props;
        this.purchasePayments = purchasePayments;
        this.edge = edge;
        this.markupPercent = markupPercent;
        this.apexIp = apexIp == null ? "" : apexIp.trim();
    }

    // ---- customer operations ----

    @Transactional(readOnly = true)
    public Map<String, Object> list(UUID businessId) {
        tenantAccess.requireBusiness(businessId, false);
        List<Map<String, Object>> items = domains
                .findByBusinessIdAndStatusNotOrderByCreatedAtDesc(businessId, Domain.REMOVED)
                .stream().map(this::view).toList();
        return map("testMode", registrar.isTestMode(), "items", items);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> search(UUID businessId, String name) {
        tenantAccess.requireBusiness(businessId, false);
        String domain = validated(name);
        boolean takenHere = domains.findByDomainAndStatusNot(domain, Domain.REMOVED).isPresent();
        RegistrarPort.Availability a = registrar.check(domain);
        return map("domain", domain, "available", a.available() && !takenHere,
                "priceCents", retail(a.priceCents()), "currency", a.currency(), "testMode", registrar.isTestMode());
    }

    /**
     * "Find your domain": checks one name across the popular extensions and returns a price for each.
     * Accepts a bare name ("mybusiness") or a full one ("mybusiness.com").
     *
     * <p>The name the customer typed always comes back first with {@code exact=true}, even when it is taken, so
     * the page can say "that one is taken". When it is taken, a few close variations on the same extension are
     * checked too (for example getmybusiness.co.za), so there is always something to choose. Every result has a
     * {@code status}: AVAILABLE, TAKEN, or UNKNOWN when the registrar could not answer for it.
     */
    public Map<String, Object> suggest(UUID businessId, String input) {
        tenantAccess.requireBusiness(businessId, false);
        String typed = DomainNames.normalise(input);
        int dot = typed.indexOf('.');
        String label = dot < 0 ? typed : typed.substring(0, dot);
        String typedTld = dot < 0 ? "" : typed.substring(dot + 1);
        if (!LABEL.matcher(label).matches()) {
            throw ApiException.badRequest("INVALID_DOMAIN",
                    "Please use only letters, numbers and dashes, for example mybusiness.");
        }
        String mainTld = TLD.matcher(typedTld).matches() ? typedTld : SUGGESTED_TLDS.get(0);
        String exact = label + "." + mainTld;
        String base = props.publishing().baseDomain();

        // First pass: the exact name plus the same name on the other extensions.
        List<String> names = new ArrayList<>();
        names.add(exact);
        for (String tld : SUGGESTED_TLDS) {
            String n = label + "." + tld;
            if (!names.contains(n)) {
                names.add(n);
            }
        }
        List<Map<String, Object>> results = new ArrayList<>(check(names, base));
        Map<String, Object> exactResult = results.get(0);

        // The exact name is taken: also try a few variations on the extension the customer wanted.
        if ("TAKEN".equals(exactResult.get("status"))) {
            List<String> variations = new ArrayList<>();
            for (String v : variations(label)) {
                String n = v + "." + mainTld;
                if (!names.contains(n) && !variations.contains(n)) {
                    variations.add(n);
                }
            }
            results.addAll(check(variations, base));
        }

        boolean registrarDown = results.stream().allMatch(r -> "UNKNOWN".equals(r.get("status")));
        if (registrarDown) {
            throw new ApiException(503, "DOMAIN_SEARCH_UNAVAILABLE",
                    "We couldn't check domain names right now. Please try again in a minute.");
        }
        // Extensions the registrar does not sell to us are left out, except the exact name the customer typed.
        results.removeIf(r -> r != exactResult && Boolean.TRUE.equals(r.get("notSold")));
        if (Boolean.TRUE.equals(exactResult.get("notSold"))) {
            exactResult.put("status", "NOT_SOLD"); // "We don't sell .xyz names", not "taken"
        }
        String currency = "ZAR";
        for (Map<String, Object> r : results) {
            r.remove("notSold");
            Object c = r.remove("currency");
            if (c != null) {
                currency = (String) c;
            }
        }
        return map("name", label, "exact", exact, "currency", currency, "testMode", registrar.isTestMode(),
                "results", results);
    }

    /** Close variations of a name, best first: "acme" gives getacme, acmesa, theacme, acmeonline, myacme. */
    static List<String> variations(String label) {
        List<String> out = new ArrayList<>();
        for (String v : List.of("get" + label, label + "sa", "the" + label, label + "online", "my" + label,
                label + "za", label + "hq")) {
            if (v.length() <= 63 && LABEL.matcher(v).matches()) {
                out.add(v);
            }
        }
        return out;
    }

    /** Asks the registrar about every name at the same time. Failures become UNKNOWN instead of disappearing. */
    private List<Map<String, Object>> check(List<String> names, String base) {
        // Registrar calls are slow network requests, so they run side by side. No database work happens in them.
        List<CompletableFuture<RegistrarPort.Availability>> checks = names.stream()
                .map(n -> DomainNames.isValid(n) && !DomainNames.isPlatformDomain(n, base)
                        ? CompletableFuture.supplyAsync(() -> registrar.check(n), SEARCH_POOL)
                        : CompletableFuture.<RegistrarPort.Availability>completedFuture(null))
                .toList();
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            Map<String, Object> r = map("domain", name);
            RegistrarPort.Availability a;
            try {
                a = checks.get(i).get(25, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw ApiException.badRequest("SEARCH_INTERRUPTED", "The search was interrupted. Please try again.");
            } catch (ExecutionException | TimeoutException e) {
                log.warn("Availability check failed for {}: {}", name, e.getMessage());
                r.put("status", "UNKNOWN");
                r.put("available", false);
                r.put("priceCents", 0L);
                out.add(r);
                continue;
            }
            if (a == null) {
                // Brightway's own domain, or a name no registry accepts: always taken.
                r.put("status", "TAKEN");
                r.put("available", false);
                r.put("priceCents", 0L);
                out.add(r);
                continue;
            }
            boolean takenHere = domains.findByDomainAndStatusNot(name, Domain.REMOVED).isPresent();
            boolean available = a.available() && !takenHere;
            r.put("status", available ? "AVAILABLE" : "TAKEN");
            r.put("available", available);
            r.put("priceCents", retail(a.priceCents()));
            r.put("currency", a.currency());
            if (!a.available() && a.priceCents() == 0) {
                r.put("notSold", true); // an extension the registrar does not sell to us
            }
            out.add(r);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> connect(UUID businessId, String name) {
        tenantAccess.requireBusiness(businessId, true);
        SiteLookup.SiteRef site = requireSite(businessId);
        String domain = validated(name);
        ensureNotInUse(domain);
        Domain d = domains.save(Domain.connected(businessId, site.websiteId(), domain, newToken()));
        record(d, "CONNECT", "dns", "PENDING", map("origin", Domain.CONNECTED));
        return view(d);
    }

    public record BuyRequest(String domain, String registrantName, String registrantEmail, String phone,
                             String address, String city, String province, String postalCode, String country,
                             Boolean acceptTerms) {
    }

    /**
     * Starts a purchase. The domain is reserved and the customer is sent to pay. It is registered with the
     * registrar only after the payment succeeds (see DomainPurchases), never before.
     */
    @Transactional
    public Map<String, Object> buy(UUID businessId, BuyRequest request) {
        tenantAccess.requireBusiness(businessId, true);
        // A website is optional: a customer can buy a domain just for email and link a website later.
        UUID websiteId = sites.byBusinessId(businessId).map(SiteLookup.SiteRef::websiteId).orElse(null);
        String domain = validated(request.domain());
        String regName = trimmed(request.registrantName());
        String regEmail = trimmed(request.registrantEmail());
        if (regName.isEmpty() || regName.length() > 160) {
            throw ApiException.badRequest("INVALID_REGISTRANT", "Please enter the full name of the person or company who will own this domain.");
        }
        if (!EMAIL.matcher(regEmail).matches() || regEmail.length() > 255) {
            throw ApiException.badRequest("INVALID_REGISTRANT", "Please enter a valid email address for the owner.");
        }
        String phone = trimmed(request.phone());
        if (!PHONE.matcher(phone).matches()) {
            throw ApiException.badRequest("INVALID_REGISTRANT", "Please enter a phone number for the owner, for example 072 123 4567.");
        }
        String address = required(request.address(), 255, "street address");
        String city = required(request.city(), 100, "town or city");
        String province = required(request.province(), 100, "province");
        String postalCode = required(request.postalCode(), 20, "postal code");
        String country = trimmed(request.country()).isEmpty() ? "ZA" : trimmed(request.country()).toUpperCase();
        if (!country.matches("[A-Z]{2}")) {
            throw ApiException.badRequest("INVALID_REGISTRANT", "Please choose the owner's country.");
        }
        if (!Boolean.TRUE.equals(request.acceptTerms())) {
            throw ApiException.badRequest("TERMS_REQUIRED",
                    "Please confirm that this domain will be registered in your name.");
        }

        Optional<Domain> existing = domains.findByDomainAndStatusNot(domain, Domain.REMOVED);
        if (existing.isPresent() && existing.get().getBusinessId().equals(businessId)
                && Domain.AWAITING_PAYMENT.equals(existing.get().getStatus())) {
            // Already started. Take them back to the same payment instead of failing.
            return checkoutView(existing.get());
        }
        ensureNotInUse(domain);
        RegistrarPort.Availability a = registrar.check(domain);
        if (!a.available()) {
            throw ApiException.conflict("DOMAIN_UNAVAILABLE", "Sorry, that domain is not available. Try another one.");
        }
        Domain d = domains.save(Domain.awaitingPayment(businessId, websiteId, domain, retail(a.priceCents()),
                regName, regEmail, phone, address, city, province, postalCode, country));
        record(d, "PURCHASE", "platform", "AWAITING_PAYMENT",
                map("priceCents", d.getPriceCents(), "registrantEmail", regEmail, "testMode", registrar.isTestMode()));
        return checkoutView(d);
    }

    /** Opens the payment again for a domain that is waiting to be paid. */
    @Transactional
    public Map<String, Object> pay(UUID businessId, UUID domainId) {
        tenantAccess.requireBusiness(businessId, true);
        Domain d = requireDomain(businessId, domainId);
        if (!Domain.AWAITING_PAYMENT.equals(d.getStatus())) {
            throw ApiException.conflict("NOT_AWAITING_PAYMENT", "This domain doesn't need a payment.");
        }
        return checkoutView(d);
    }

    private Map<String, Object> checkoutView(Domain d) {
        PurchasePayments.Charge charge = purchasePayments.chargeForDomain(d.getBusinessId(), d.getId(),
                d.getPriceCents(), "Domain " + d.getDomain() + ", first year");
        Map<String, Object> m = view(d);
        m.put("paymentId", charge.paymentId().toString());
        m.put("checkoutUrl", charge.redirectUrl());
        m.put("amountCents", d.getPriceCents());
        if (charge.manual()) {
            // Bank transfer: nothing to open. The domain is registered once staff confirm the money arrived.
            m.put("manual", true);
            m.put("reference", charge.reference());
            m.put("bankDetails", charge.bankDetails());
        }
        return m;
    }

    /** Price shown to the customer: the registrar's price plus Brightway's markup. */
    long retail(long wholesaleCents) {
        return Math.round(wholesaleCents * (100 + markupPercent) / 100.0);
    }

    private static String trimmed(String value) {
        return value == null ? "" : value.trim();
    }

    private static String required(String value, int max, String what) {
        String v = trimmed(value);
        if (v.isEmpty() || v.length() > max) {
            throw ApiException.badRequest("INVALID_REGISTRANT", "Please enter the owner's " + what + ".");
        }
        return v;
    }

    @Transactional
    public Map<String, Object> verify(UUID businessId, UUID domainId) {
        tenantAccess.requireBusiness(businessId, true);
        Domain d = requireDomain(businessId, domainId);
        if (Domain.ACTIVE.equals(d.getStatus())) {
            return view(d);
        }
        boolean found = dns.txtRecords(TXT_PREFIX + d.getDomain()).stream()
                .anyMatch(v -> v.equals(TXT_VALUE_PREFIX + d.getVerificationToken()));
        if (found) {
            try {
                edge.attach(d.getDomain());
            } catch (RuntimeException e) {
                // Ownership is proven but the secure connection could not be switched on. Stay pending so the
                // customer can press "Check my domain now" again, instead of showing a site that does not load.
                log.error("Could not add {} to the edge ({}): {}", d.getDomain(), edge.providerName(), e.getMessage());
                d.markStillWaiting("We confirmed your domain, but we couldn't switch on its secure connection yet. "
                        + "Please try again in a few minutes.", false);
                record(d, "VERIFY", edge.providerName(), "EDGE_FAILED", map("error", String.valueOf(e.getMessage())));
                return view(domains.save(d));
            }
            d.markVerified();
            record(d, "VERIFY", "dns", "OK", map());
            if (!edge.isNoop()) {
                record(d, "VERIFY", edge.providerName(), "EDGE_OK", map());
            }
        } else {
            boolean expired = Duration.between(d.getCreatedAt(), Instant.now()).compareTo(GIVE_UP_AFTER) > 0;
            d.markStillWaiting("We can't see your domain details yet. Changes can take a few hours to show up.", expired);
            record(d, "VERIFY", "dns", "NOT_FOUND", map());
        }
        return view(domains.save(d));
    }

    /** Puts a domain the customer already owns in front of their website. */
    @Transactional
    public Map<String, Object> useForWebsite(UUID businessId, UUID domainId) {
        tenantAccess.requireBusiness(businessId, true);
        Domain d = requireDomain(businessId, domainId);
        if (d.getWebsiteId() != null) {
            return view(d);
        }
        if (!Domain.ACTIVE.equals(d.getStatus())) {
            throw ApiException.conflict("DOMAIN_NOT_READY", "This domain is not ready yet. Please try again once it is set up.");
        }
        SiteLookup.SiteRef site = requireSite(businessId);
        try {
            edge.attach(d.getDomain());
        } catch (RuntimeException e) {
            log.error("Could not add {} to the edge ({}): {}", d.getDomain(), edge.providerName(), e.getMessage());
            record(d, "CONNECT", edge.providerName(), "EDGE_FAILED", map("error", String.valueOf(e.getMessage())));
            throw ApiException.conflict("EDGE_FAILED", "We couldn't switch on your website for this domain yet. Please try again in a few minutes.");
        }
        d.linkToWebsite(site.websiteId());
        domains.save(d);
        record(d, "CONNECT", "platform", "LINKED", map("websiteId", site.websiteId().toString()));
        return view(d);
    }

    @Transactional
    public Map<String, Object> remove(UUID businessId, UUID domainId) {
        tenantAccess.requireBusiness(businessId, true);
        Domain d = requireDomain(businessId, domainId);
        if (Domain.REGISTERING.equals(d.getStatus())) {
            throw ApiException.conflict("PAID_REGISTERING",
                    "You have paid for this domain and we are setting it up. Please contact us through the Support page if you need to cancel.");
        }
        boolean wasLive = Domain.ACTIVE.equals(d.getStatus());
        d.markRemoved();
        domains.save(d);
        record(d, "REMOVE", "platform", "OK", map());
        if (wasLive && d.getWebsiteId() != null) {
            try {
                edge.detach(d.getDomain());
            } catch (RuntimeException e) {
                // The customer's site no longer routes to this domain either way. Leave a trail to clean up.
                log.warn("Could not remove {} from the edge ({}): {}", d.getDomain(), edge.providerName(), e.getMessage());
                record(d, "REMOVE", edge.providerName(), "EDGE_FAILED", map("error", String.valueOf(e.getMessage())));
            }
        }
        return map("removed", true);
    }

    // ---- public resolution (no tenant context: these answer "which site is this host?") ----

    /** Maps a request host to the address of the website that should answer it. */
    @Transactional(readOnly = true)
    public Optional<String> resolveHost(String host) {
        String h = DomainNames.normalise(host);
        String base = props.publishing().baseDomain().toLowerCase();
        if (h.endsWith("." + base)) {
            String label = h.substring(0, h.length() - base.length() - 1);
            return platformLabel(label);
        }
        return activeCustomDomain(h).filter(d -> d.getWebsiteId() != null)
                .flatMap(d -> sites.byWebsiteId(d.getWebsiteId())).map(SiteLookup.SiteRef::subdomain);
    }

    /** Used by the TLS terminator before it requests a certificate for a hostname. */
    @Transactional(readOnly = true)
    public boolean tlsAllowed(String host) {
        String h = DomainNames.normalise(host);
        String base = props.publishing().baseDomain().toLowerCase();
        if (h.endsWith("." + base)) {
            String label = h.substring(0, h.length() - base.length() - 1);
            return platformLabel(label).flatMap(sites::bySubdomain).isPresent();
        }
        return activeCustomDomain(h).filter(d -> d.getWebsiteId() != null).isPresent();
    }

    // ---- internals ----

    private Optional<String> platformLabel(String label) {
        if (!SubdomainPolicy.isValid(label) || SubdomainPolicy.isReserved(label)) {
            return Optional.empty();
        }
        return Optional.of(label);
    }

    private Optional<Domain> activeCustomDomain(String host) {
        Optional<Domain> exact = domains.findByDomainAndStatus(host, Domain.ACTIVE);
        if (exact.isPresent() || !host.startsWith("www.")) {
            return exact;
        }
        return domains.findByDomainAndStatus(host.substring(4), Domain.ACTIVE);
    }

    private SiteLookup.SiteRef requireSite(UUID businessId) {
        return sites.byBusinessId(businessId).orElseThrow(() -> ApiException.badRequest("NO_WEBSITE",
                "Please create your website first, then connect your domain."));
    }

    private Domain requireDomain(UUID businessId, UUID domainId) {
        return domains.findByIdAndBusinessId(domainId, businessId)
                .filter(d -> !Domain.REMOVED.equals(d.getStatus()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that domain."));
    }

    private String validated(String input) {
        String domain = DomainNames.normalise(input);
        if (!DomainNames.isValid(domain)) {
            throw ApiException.badRequest("INVALID_DOMAIN",
                    "That doesn't look like a domain name. It should look like mybusiness.co.za");
        }
        if (DomainNames.isPlatformDomain(domain, props.publishing().baseDomain())) {
            throw ApiException.badRequest("PLATFORM_DOMAIN",
                    "That is a Brightway domain. Use the “My domain” tab to change it.");
        }
        return domain;
    }

    private void ensureNotInUse(String domain) {
        if (domains.findByDomainAndStatusNot(domain, Domain.REMOVED).isPresent()) {
            throw ApiException.conflict("DOMAIN_IN_USE", "That domain is already connected to a website.");
        }
    }

    private void record(Domain d, String type, String provider, String status, Map<String, Object> detail) {
        transactions.save(new DomainTransaction(d.getId(), d.getBusinessId(), type, provider, status, detail));
    }

    private static String newToken() {
        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    Map<String, Object> view(Domain d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId().toString());
        m.put("domain", d.getDomain());
        m.put("origin", d.getOrigin());
        m.put("status", d.getStatus());
        m.put("statusLabel", switch (d.getStatus()) {
            case Domain.ACTIVE -> "Connected";
            case Domain.AWAITING_PAYMENT -> "Waiting for payment";
            case Domain.REGISTERING -> "Paid. Setting up your domain";
            case Domain.FAILED -> "We couldn't connect it yet";
            default -> "Waiting for your domain details";
        });
        m.put("hasWebsite", d.getWebsiteId() != null);
        m.put("lastCheckedAt", d.getLastCheckedAt() == null ? null : d.getLastCheckedAt().toString());
        m.put("message", d.getFailureReason());
        if (Domain.PURCHASED.equals(d.getOrigin())) {
            m.put("expiresAt", d.getExpiresAt() == null ? null : d.getExpiresAt().toString());
            m.put("registrantName", d.getRegistrantName());
            m.put("registrantEmail", d.getRegistrantEmail());
            m.put("priceCents", d.getPriceCents());
        }
        if (Domain.CONNECTED.equals(d.getOrigin()) && !Domain.ACTIVE.equals(d.getStatus())) {
            List<Map<String, Object>> records = new ArrayList<>();
            records.add(map("purpose", "Shows us this domain is yours", "type", "TXT",
                    "name", TXT_PREFIX + d.getDomain(), "value", TXT_VALUE_PREFIX + d.getVerificationToken()));
            boolean apex = DomainNames.isApex(d.getDomain());
            if (apex && !apexIp.isEmpty()) {
                // A main domain cannot use a CNAME, so it points at the edge's address instead.
                records.add(map("purpose", "Sends visitors to your website", "type", "A",
                        "name", d.getDomain(), "value", apexIp));
            } else {
                records.add(map("purpose", "Sends visitors to your website", "type", "CNAME",
                        "name", d.getDomain(), "value", props.publishing().cnameTarget()));
            }
            m.put("records", records);
            if (apex && apexIp.isEmpty()) {
                m.put("note", "Some providers don't allow the second detail on a main domain. If yours doesn't, "
                        + "connect www." + d.getDomain() + " instead, or contact us through the Support page and we will help.");
            }
        }
        return m;
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}
