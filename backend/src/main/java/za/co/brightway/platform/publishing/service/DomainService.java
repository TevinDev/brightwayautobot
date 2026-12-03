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
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.publishing.dns.DnsTxtVerifier;
import za.co.brightway.platform.publishing.domain.Domain;
import za.co.brightway.platform.publishing.domain.DomainRenewal;
import za.co.brightway.platform.publishing.domain.DomainTransaction;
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
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String TXT_PREFIX = "_brightway-verify.";
    private static final String TXT_VALUE_PREFIX = "brightway-verify=";
    static final Duration GIVE_UP_AFTER = Duration.ofDays(7);

    private final TenantAccess tenantAccess;
    private final SiteLookup sites;
    private final RegistrarPort registrar;
    private final DnsTxtVerifier dns;
    private final DomainRepository domains;
    private final DomainTransactionRepository transactions;
    private final DomainRenewalRepository renewals;
    private final AppProperties props;

    public DomainService(TenantAccess tenantAccess, SiteLookup sites, RegistrarPort registrar,
                         DnsTxtVerifier dns, DomainRepository domains,
                         DomainTransactionRepository transactions, DomainRenewalRepository renewals,
                         AppProperties props) {
        this.tenantAccess = tenantAccess;
        this.sites = sites;
        this.registrar = registrar;
        this.dns = dns;
        this.domains = domains;
        this.transactions = transactions;
        this.renewals = renewals;
        this.props = props;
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
                "priceCents", a.priceCents(), "currency", a.currency(), "testMode", registrar.isTestMode());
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

    public record BuyRequest(String domain, String registrantName, String registrantEmail, Boolean acceptTerms) {
    }

    @Transactional
    public Map<String, Object> buy(UUID businessId, BuyRequest request) {
        tenantAccess.requireBusiness(businessId, true);
        SiteLookup.SiteRef site = requireSite(businessId);
        String domain = validated(request.domain());
        String regName = request.registrantName() == null ? "" : request.registrantName().trim();
        String regEmail = request.registrantEmail() == null ? "" : request.registrantEmail().trim();
        if (regName.isEmpty() || regName.length() > 160) {
            throw ApiException.badRequest("INVALID_REGISTRANT", "Please enter the full name of the person or company who will own this address.");
        }
        if (!EMAIL.matcher(regEmail).matches() || regEmail.length() > 255) {
            throw ApiException.badRequest("INVALID_REGISTRANT", "Please enter a valid email address for the owner.");
        }
        if (!Boolean.TRUE.equals(request.acceptTerms())) {
            throw ApiException.badRequest("TERMS_REQUIRED",
                    "Please confirm that this address will be registered in your name.");
        }
        ensureNotInUse(domain);
        RegistrarPort.Availability a = registrar.check(domain);
        if (!a.available()) {
            throw ApiException.conflict("DOMAIN_UNAVAILABLE", "Sorry, that address is not available. Try another one.");
        }
        RegistrarPort.Registration reg;
        try {
            reg = registrar.register(new RegistrarPort.RegistrationRequest(domain, regName, regEmail, 1));
        } catch (RuntimeException e) {
            log.error("Registrar {} failed to register {}", registrar.providerName(), domain, e);
            throw new ApiException(502, "REGISTRAR_ERROR",
                    "We couldn't register that address right now. Please try again, or message us on WhatsApp.");
        }
        Domain d = domains.save(Domain.purchased(businessId, site.websiteId(), domain, reg.reference(),
                regName, regEmail, reg.expiresAt()));
        renewals.save(new DomainRenewal(d.getId(), Instant.now(), reg.expiresAt(), a.priceCents()));
        record(d, "PURCHASE", registrar.providerName(), "OK",
                map("priceCents", a.priceCents(), "registrantEmail", regEmail, "testMode", registrar.isTestMode()));
        return view(d);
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
            d.markVerified();
            record(d, "VERIFY", "dns", "OK", map());
        } else {
            boolean expired = Duration.between(d.getCreatedAt(), Instant.now()).compareTo(GIVE_UP_AFTER) > 0;
            d.markStillWaiting("We can't see your address details yet. Changes can take a few hours to show up.", expired);
            record(d, "VERIFY", "dns", "NOT_FOUND", map());
        }
        return view(domains.save(d));
    }

    @Transactional
    public Map<String, Object> remove(UUID businessId, UUID domainId) {
        tenantAccess.requireBusiness(businessId, true);
        Domain d = requireDomain(businessId, domainId);
        d.markRemoved();
        domains.save(d);
        record(d, "REMOVE", "platform", "OK", map());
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
        return activeCustomDomain(h).flatMap(d -> sites.byWebsiteId(d.getWebsiteId())).map(SiteLookup.SiteRef::subdomain);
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
        return activeCustomDomain(h).isPresent();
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
                "Please create your website first, then connect your address."));
    }

    private Domain requireDomain(UUID businessId, UUID domainId) {
        return domains.findByIdAndBusinessId(domainId, businessId)
                .filter(d -> !Domain.REMOVED.equals(d.getStatus()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that address."));
    }

    private String validated(String input) {
        String domain = DomainNames.normalise(input);
        if (!DomainNames.isValid(domain)) {
            throw ApiException.badRequest("INVALID_DOMAIN",
                    "That doesn't look like a website address. It should look like mybusiness.co.za");
        }
        if (DomainNames.isPlatformDomain(domain, props.publishing().baseDomain())) {
            throw ApiException.badRequest("PLATFORM_DOMAIN",
                    "That is a Brightway address. Use the “My website address” tab to change it.");
        }
        return domain;
    }

    private void ensureNotInUse(String domain) {
        if (domains.findByDomainAndStatusNot(domain, Domain.REMOVED).isPresent()) {
            throw ApiException.conflict("DOMAIN_IN_USE", "That address is already connected to a website.");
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
            case Domain.FAILED -> "We couldn't connect it yet";
            default -> "Waiting for your address details";
        });
        m.put("lastCheckedAt", d.getLastCheckedAt() == null ? null : d.getLastCheckedAt().toString());
        m.put("message", d.getFailureReason());
        if (Domain.PURCHASED.equals(d.getOrigin())) {
            m.put("expiresAt", d.getExpiresAt() == null ? null : d.getExpiresAt().toString());
            m.put("registrantName", d.getRegistrantName());
            m.put("registrantEmail", d.getRegistrantEmail());
        }
        if (Domain.CONNECTED.equals(d.getOrigin()) && !Domain.ACTIVE.equals(d.getStatus())) {
            List<Map<String, Object>> records = new ArrayList<>();
            records.add(map("purpose", "Shows us this address is yours", "type", "TXT",
                    "name", TXT_PREFIX + d.getDomain(), "value", TXT_VALUE_PREFIX + d.getVerificationToken()));
            records.add(map("purpose", "Sends visitors to your website", "type", "CNAME",
                    "name", d.getDomain(), "value", props.publishing().cnameTarget()));
            m.put("records", records);
            if (DomainNames.isApex(d.getDomain())) {
                m.put("note", "Some providers don't allow the second detail on a main address. If yours doesn't, "
                        + "connect www." + d.getDomain() + " instead, or message us on WhatsApp and we will help.");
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
