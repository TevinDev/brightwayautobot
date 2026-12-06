package za.co.brightway.platform.shared.config;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;
/**
 * Stops the application from starting in production (profile "prod") with development defaults.
 * Every problem is listed at once so it can be fixed in one go.
 */
@Component
@Profile("prod")
public class ProductionGuard {
    static final String DEFAULT_JWT = "change-me-in-env-32-bytes-minimum!!";
    static final String DEFAULT_WEBHOOK = "dev-webhook-secret-change-me";
    private final AppProperties props;
    private final String webhookSecret;
    private final String paymentsProvider;
    private final String registrarProvider;
    private final boolean payfastSandbox;
    private final String corsOrigins;
    public ProductionGuard(AppProperties props,
                           @Value("${brightway.payments.webhook-secret:}") String webhookSecret,
                           @Value("${brightway.payments.provider:mock}") String paymentsProvider,
                           @Value("${brightway.registrar.provider:mock}") String registrarProvider,
                           @Value("${brightway.payments.payfast.sandbox:true}") boolean payfastSandbox,
                           @Value("${brightway.cors.allowed-origins:}") String corsOrigins) {
        this.props = props;
        this.webhookSecret = webhookSecret;
        this.paymentsProvider = paymentsProvider;
        this.registrarProvider = registrarProvider;
        this.payfastSandbox = payfastSandbox;
        this.corsOrigins = corsOrigins;
    }
    @PostConstruct
    void check() {
        List<String> problems = problems();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Refusing to start in production:\n - " + String.join("\n - ", problems));
        }
        if (!props.security().staffTwoFactor()) {
            org.slf4j.LoggerFactory.getLogger(ProductionGuard.class).warn("STAFF_TWO_FACTOR=false: staff sign in "
                    + "with a password only. Anyone with a staff password can confirm payments. Turn it back on soon.");
        }
    }
    List<String> problems() {
        List<String> p = new ArrayList<>();
        var sec = props.security();
        String jwt = sec.jwtSecret();
        if (jwt == null || jwt.length() < 32 || DEFAULT_JWT.equals(jwt)) {
            p.add("JWT_SECRET must be a random secret of at least 32 characters.");
        }
        if (sec.dataKey() == null || sec.dataKey().length() < 32) {
            p.add("DATA_ENCRYPTION_KEY must be set (at least 32 random characters) and never changed afterwards.");
        }
        if (!sec.cookieSecure()) {
            p.add("COOKIE_SECURE must be true (the site must be served over HTTPS).");
        }
        if (!sec.requireEmailVerification()) {
            // Allowed on purpose (for example while email delivery is being set up), but never silently.
            org.slf4j.LoggerFactory.getLogger(ProductionGuard.class).warn("REQUIRE_EMAIL_VERIFICATION=false: new "
                    + "accounts are NOT asked to confirm their email address, so anyone can sign up with an address "
                    + "they do not own. Set it back to true once email delivery works.");
        }
        String mailMode = props.mail().mode();
        if (!"smtp".equalsIgnoreCase(mailMode) && !"resend".equalsIgnoreCase(mailMode)) {
            p.add("MAIL_MODE must be smtp or resend, otherwise customers never receive their emails.");
        }
        if (props.mail().baseUrl() == null || !props.mail().baseUrl().startsWith("https://")) {
            p.add("APP_BASE_URL must be the public https address of the app.");
        }
        if (webhookSecret == null || webhookSecret.isBlank() || DEFAULT_WEBHOOK.equals(webhookSecret)) {
            p.add("PAYMENT_WEBHOOK_SECRET must be set to a random value.");
        }
        if (corsOrigins == null || corsOrigins.isBlank() || corsOrigins.contains("localhost")) {
            p.add("BRIGHTWAY_CORS_ALLOWED_ORIGINS must list the public app address (not localhost).");
        }
        if ("mock".equalsIgnoreCase(paymentsProvider)) {
            p.add("PAYMENTS_PROVIDER is mock: no real payment would be taken. Use payfast or eft.");
        } else if ("payfast".equalsIgnoreCase(paymentsProvider) && payfastSandbox) {
            // Only PayFast has a sandbox. EFT payments are real bank transfers confirmed by staff.
            p.add("PAYFAST_SANDBOX is true: payments would not be real. Set it to false when you are ready to take money.");
        }
        if ("mock".equalsIgnoreCase(registrarProvider)) {
            p.add("REGISTRAR_PROVIDER is mock: customers would not receive real domains. Use hostafrica.");
        }
        return p;
    }
}
