package za.co.brightway.platform.shared.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * A real registrar spends Brightway's own reseller credit. If customers can "pay" with practice money at the same
 * time, anyone can get a real domain bought for nothing. This stops the app from starting in that combination.
 *
 * <p>To try one real registration with practice payments on purpose, set
 * {@code REGISTRAR_ALLOW_WITH_TEST_PAYMENTS=true}. Never set it on a public server.
 */
@Component
@ConditionalOnProperty(name = "brightway.registrar.provider", havingValue = "hostafrica")
public class LiveRegistrarGuard {

    private final String paymentsProvider;
    private final boolean payfastSandbox;
    private final boolean allowWithTestPayments;

    public LiveRegistrarGuard(@Value("${brightway.payments.provider:mock}") String paymentsProvider,
                              @Value("${brightway.payments.payfast.sandbox:true}") boolean payfastSandbox,
                              @Value("${brightway.registrar.allow-with-test-payments:false}") boolean allowWithTestPayments) {
        this.paymentsProvider = paymentsProvider;
        this.payfastSandbox = payfastSandbox;
        this.allowWithTestPayments = allowWithTestPayments;
    }

    @PostConstruct
    void check() {
        if (allowWithTestPayments || !paymentsAreTestOnly()) {
            return;
        }
        throw new IllegalStateException("REGISTRAR_PROVIDER=hostafrica spends your HostAfrica credit, but payments are "
                + "practice only (PAYMENTS_PROVIDER=" + paymentsProvider
                + ("payfast".equalsIgnoreCase(paymentsProvider) ? ", PAYFAST_SANDBOX=true" : "") + "). "
                + "Customers could get real domains without paying. Use real payments (PAYMENTS_PROVIDER=payfast with "
                + "PAYFAST_SANDBOX=false, or eft), or set REGISTRAR_ALLOW_WITH_TEST_PAYMENTS=true to test on purpose.");
    }

    private boolean paymentsAreTestOnly() {
        if ("mock".equalsIgnoreCase(paymentsProvider)) {
            return true;
        }
        return "payfast".equalsIgnoreCase(paymentsProvider) && payfastSandbox;
    }
}
