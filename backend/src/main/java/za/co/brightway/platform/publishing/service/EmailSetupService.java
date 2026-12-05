package za.co.brightway.platform.publishing.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.publishing.dns.DnsMailLookup;
import za.co.brightway.platform.publishing.dns.DnsTxtVerifier;
import za.co.brightway.platform.publishing.domain.Domain;
import za.co.brightway.platform.publishing.repo.DomainRepository;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/**
 * Guided business email for a customer's own domain.
 *
 * <p>We do not host mailboxes and we do not change a domain's DNS. This tells the customer which provider
 * options exist, shows the exact records to add for the one whose records we know, and reads the domain's
 * live DNS to say what is connected today. Adding records is done by the customer where the domain's DNS is
 * managed, or by us on request for a domain bought through Brightway.
 */
@Service
public class EmailSetupService {

    private static final String ZOHO = "ZOHO";
    private static final String HMAIL = "HMAIL";

    private final TenantAccess tenantAccess;
    private final DomainRepository domains;
    private final DnsMailLookup mail;
    private final DnsTxtVerifier txt;
    private final String hmailOrderUrl;

    public EmailSetupService(TenantAccess tenantAccess, DomainRepository domains, DnsMailLookup mail,
                             DnsTxtVerifier txt,
                             @Value("${brightway.email.hmail-order-url:https://hostafrica.co.za}") String hmailOrderUrl) {
        this.tenantAccess = tenantAccess;
        this.domains = domains;
        this.mail = mail;
        this.txt = txt;
        this.hmailOrderUrl = hmailOrderUrl;
    }

    /** The customer's live domains and the options for setting up email on them. */
    @Transactional(readOnly = true)
    public Map<String, Object> overview(UUID businessId) {
        tenantAccess.requireBusiness(businessId, false);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Domain d : domains.findByBusinessIdAndStatusNotOrderByCreatedAtDesc(businessId, Domain.REMOVED)) {
            if (Domain.ACTIVE.equals(d.getStatus())) {
                items.add(domainView(d));
            }
        }
        return map("domains", items, "providers", providers());
    }

    /** Looks at the domain's DNS again. Used by the "Check my email setup" button. */
    @Transactional(readOnly = true)
    public Map<String, Object> check(UUID businessId, UUID domainId) {
        tenantAccess.requireBusiness(businessId, false);
        Domain d = domains.findByIdAndBusinessId(domainId, businessId)
                .filter(x -> Domain.ACTIVE.equals(x.getStatus()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that domain."));
        return domainView(d);
    }

    // ---- what is live on a domain ----

    private Map<String, Object> domainView(Domain d) {
        List<DnsMailLookup.Mx> mx = mail.mxRecords(d.getDomain());
        String provider = detect(mx);
        List<String> spf = txt.txtRecords(d.getDomain()).stream()
                .filter(v -> v.toLowerCase(Locale.ROOT).startsWith("v=spf1")).toList();
        List<Map<String, Object>> hosts = mx.stream().map(m -> map("priority", m.priority(), "host", m.host())).toList();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId().toString());
        m.put("domain", d.getDomain());
        // We hold the DNS for domains we registered, so the customer cannot add records themselves.
        m.put("dnsManagedByUs", Domain.PURCHASED.equals(d.getOrigin()));
        m.put("mx", hosts);
        m.put("detectedProvider", provider);
        m.put("detectedLabel", label(provider));
        m.put("hasEmail", !mx.isEmpty());
        m.put("spfFound", !spf.isEmpty());
        m.put("spfCount", spf.size());
        m.put("summary", summary(provider, mx.isEmpty(), spf.size()));
        return m;
    }

    static String detect(List<DnsMailLookup.Mx> mx) {
        if (mx.isEmpty()) {
            return "NONE";
        }
        String host = mx.get(0).host();
        if (host.matches(".*\\.zoho\\.(com|eu|in|com\\.au|jp|sa|com\\.cn)$")) {
            return ZOHO;
        }
        if (host.endsWith(".google.com") || host.endsWith(".googlemail.com")) {
            return "GOOGLE";
        }
        if (host.endsWith(".outlook.com")) {
            return "MICROSOFT";
        }
        if (host.endsWith(".titan.email")) {
            return "TITAN";
        }
        return "OTHER";
    }

    private static String label(String provider) {
        return switch (provider) {
            case ZOHO -> "Zoho Mail";
            case "GOOGLE" -> "Google Workspace";
            case "MICROSOFT" -> "Microsoft 365";
            case "TITAN" -> "Titan Email";
            case "OTHER" -> "Another email provider";
            default -> "No email set up yet";
        };
    }

    private static String summary(String provider, boolean noMx, int spfCount) {
        if (noMx) {
            return "No email is set up on this domain yet. Choose an option below.";
        }
        String base = "Email for this domain is delivered to " + label(provider) + ".";
        if (spfCount > 1) {
            return base + " Warning: the domain has more than one SPF record. Mail can be rejected until they are "
                    + "combined into one.";
        }
        return base;
    }

    // ---- the options ----

    private List<Map<String, Object>> providers() {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(map(
                "code", HMAIL,
                "name", "HostAfrica HMailPlus",
                "price", "From R36 per mailbox per month",
                "description", "Local South African email with webmail, and it works in Outlook and on your phone. "
                        + "You order it from HostAfrica and pay them directly.",
                "orderUrl", hmailOrderUrl,
                "steps", List.of(
                        "Order HMailPlus for your domain. Choose “I will update my domain DNS” when asked.",
                        "HostAfrica shows you the records to add. Send them to us, or add them yourself.",
                        "Come back here and tap “Check my email setup”."),
                "records", List.of()));
        list.add(map(
                "code", ZOHO,
                "name", "Zoho Mail",
                "price", "Free for up to 5 mailboxes",
                "description", "Free business email on your own domain. On the free plan you read your email in a "
                        + "web browser or the Zoho app. You cannot connect it to Outlook or the phone's own mail app. "
                        + "Paid plans from about $1 per user per month remove that limit.",
                "orderUrl", "https://www.zoho.com/mail/",
                "steps", List.of(
                        "Create a free Zoho Mail account and add your domain. Zoho gives you a verification code to add first.",
                        "Add the records below. Zoho shows you its own DKIM record, add that one too.",
                        "Come back here and tap “Check my email setup”."),
                "records", List.of(
                        map("purpose", "Delivers email to Zoho (first choice)", "type", "MX", "name", "@",
                                "value", "mx.zoho.com", "priority", 10),
                        map("purpose", "Delivers email to Zoho (backup)", "type", "MX", "name", "@",
                                "value", "mx2.zoho.com", "priority", 20),
                        map("purpose", "Delivers email to Zoho (second backup)", "type", "MX", "name", "@",
                                "value", "mx3.zoho.com", "priority", 50),
                        map("purpose", "Stops your email from landing in spam", "type", "TXT", "name", "@",
                                "value", "v=spf1 include:zoho.com ~all", "priority", null)),
                "note", "These are for Zoho's main (zoho.com) servers. If Zoho shows different servers for your "
                        + "account, use the ones Zoho shows. If you already have an SPF record, add include:zoho.com to "
                        + "it instead of creating a second one."));
        return list;
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}
