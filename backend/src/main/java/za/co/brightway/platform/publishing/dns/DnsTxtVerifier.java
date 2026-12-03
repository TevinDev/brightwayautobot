package za.co.brightway.platform.publishing.dns;

import java.util.List;

/** Looks up TXT records so we can confirm a customer controls a domain they already own. */
public interface DnsTxtVerifier {

    /** All TXT values published at the given name. Empty when none exist or the lookup fails. */
    List<String> txtRecords(String name);
}
