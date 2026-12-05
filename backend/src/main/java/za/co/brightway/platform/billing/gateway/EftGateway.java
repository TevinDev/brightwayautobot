package za.co.brightway.platform.billing.gateway;

import jakarta.annotation.PostConstruct;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Bank transfer (EFT) while no card provider is connected. Nothing is charged online: each payment gets its own
 * reference, the customer pays into Brightway's bank account with that reference, and staff mark the payment as
 * received in the admin area (BillingService.confirmManualPayment). Turn on with PAYMENTS_PROVIDER=eft.
 */
@Component
@ConditionalOnProperty(name = "brightway.payments.provider", havingValue = "eft")
public class EftGateway implements PaymentGatewayPort {

    private static final Logger log = LoggerFactory.getLogger(EftGateway.class);
    /** No 0/O/1/I so a reference read off a statement or typed on a phone is not misread. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String bankName;
    private final String accountName;
    private final String accountNumber;
    private final String accountType;
    private final String branchCode;

    public EftGateway(@Value("${brightway.payments.eft.bank-name:}") String bankName,
                      @Value("${brightway.payments.eft.account-name:}") String accountName,
                      @Value("${brightway.payments.eft.account-number:}") String accountNumber,
                      @Value("${brightway.payments.eft.account-type:Cheque}") String accountType,
                      @Value("${brightway.payments.eft.branch-code:}") String branchCode) {
        this.bankName = bankName.trim();
        this.accountName = accountName.trim();
        this.accountNumber = accountNumber.trim();
        this.accountType = accountType.trim();
        this.branchCode = branchCode.trim();
    }

    @PostConstruct
    void check() {
        if (bankName.isEmpty() || accountName.isEmpty() || accountNumber.isEmpty()) {
            throw new IllegalStateException("PAYMENTS_PROVIDER=eft needs EFT_BANK_NAME, EFT_ACCOUNT_NAME and "
                    + "EFT_ACCOUNT_NUMBER, otherwise customers would be shown empty bank details.");
        }
        log.info("EFT payments are active. Staff must confirm each payment in the admin area.");
    }

    @Override
    public String providerName() {
        return "eft";
    }

    @Override
    public boolean isTestMode() {
        return false;
    }

    @Override
    public boolean isManual() {
        return true;
    }

    /** Creates the customer's payment reference, for example BW-K7M2QX9P. There is no page to send them to. */
    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        StringBuilder ref = new StringBuilder("BW-");
        for (int i = 0; i < 8; i++) {
            ref.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return new Checkout(ref.toString(), null);
    }

    @Override
    public Map<String, String> manualInstructions(String reference) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("bankName", bankName);
        m.put("accountName", accountName);
        m.put("accountNumber", accountNumber);
        if (!accountType.isEmpty()) {
            m.put("accountType", accountType);
        }
        if (!branchCode.isEmpty()) {
            m.put("branchCode", branchCode);
        }
        m.put("reference", reference);
        return m;
    }

    /** Bank transfers are confirmed by staff, never by a message from outside. */
    @Override
    public Optional<PaymentEvent> parseWebhook(String rawBody, Map<String, String> headers) {
        return Optional.empty();
    }
}
