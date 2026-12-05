package za.co.brightway.platform.publishing.edge;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Default. Used when the edge is the Caddyfile (which asks the platform on demand) or is set up by hand. */
@Component
@ConditionalOnProperty(name = "brightway.edge.provider", havingValue = "none", matchIfMissing = true)
public class NoopEdgeDomains implements EdgeDomainPort {

    @Override
    public String providerName() {
        return "none";
    }

    @Override
    public boolean isNoop() {
        return true;
    }

    @Override
    public void attach(String domain) {
        // nothing to do
    }

    @Override
    public void detach(String domain) {
        // nothing to do
    }
}
