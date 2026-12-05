package za.co.brightway.platform.publishing.registrar;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * DEVELOPMENT AND TEST ONLY. Pretends to be a registrar: nothing is registered anywhere.
 * Rules: names containing "taken" are unavailable, as is anything already "registered" here.
 * Replace with a real reseller adapter before selling domains.
 */
@Component
@ConditionalOnProperty(name = "brightway.registrar.provider", havingValue = "mock", matchIfMissing = true)
public class MockRegistrar implements RegistrarPort {

    private static final Logger log = LoggerFactory.getLogger(MockRegistrar.class);
    private static final Set<String> SA_SUFFIXES = Set.of(".co.za", ".org.za", ".net.za", ".web.za");

    private final Map<String, Registration> registered = new ConcurrentHashMap<>();

    @PostConstruct
    void warn() {
        log.warn("MOCK registrar is active. No real domains are registered. Set brightway.registrar.provider "
                + "to a real adapter before selling domains.");
    }

    @Override
    public String providerName() {
        return "mock";
    }

    @Override
    public boolean isTestMode() {
        return true;
    }

    @Override
    public Availability check(String domain) {
        boolean free = !domain.contains("taken") && !registered.containsKey(domain);
        boolean sa = SA_SUFFIXES.stream().anyMatch(domain::endsWith);
        return new Availability(free, sa ? 11500 : 24900, "ZAR");
    }

    @Override
    public Registration register(RegistrationRequest request) {
        // Registering the same domain twice returns the first result, like a real adapter must.
        return registered.computeIfAbsent(request.domain(), name -> {
            if (name.contains("taken")) {
                throw new IllegalStateException("Domain is not available: " + name);
            }
            return new Registration("mock-" + UUID.randomUUID(),
                    Instant.now().plus(365L * request.years(), ChronoUnit.DAYS));
        });
    }
}
