package za.co.brightway.platform.publishing.edge;

/**
 * The service in front of the website app that answers for customer domains and issues their secure
 * connection (for example Vercel). When a customer's domain is confirmed, the edge has to be told to accept it.
 *
 * <p>Both calls must be safe to repeat. A failure throws {@link IllegalStateException} with a message that is
 * safe to log (it never contains a secret).
 */
public interface EdgeDomainPort {

    /** Short provider name, stored in the transaction trail. */
    String providerName();

    /** True when this port does nothing (the edge is configured by hand or by the Caddyfile). */
    boolean isNoop();

    /** Makes the edge answer for this host. Does nothing if it already does. */
    void attach(String domain);

    /** Stops the edge answering for this host. Does nothing if it already does not. */
    void detach(String domain);
}
