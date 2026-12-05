package za.co.brightway.platform.publishing.dns;

import java.util.List;

/** Looks up where a domain's email is delivered, so the email setup page can tell the customer what is live. */
public interface DnsMailLookup {

    /** One MX record. A lower priority number is tried first. */
    record Mx(int priority, String host) {
    }

    /** MX records for the domain, lowest priority first. Empty when none exist or the lookup fails. */
    List<Mx> mxRecords(String domain);
}
