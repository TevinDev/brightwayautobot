package za.co.brightway.platform.shop.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Append-only record of a bank detail change. Stores only the bank name and last 4 digits. */
@Entity
@Table(name = "shop_bank_changes")
public class BankChange {

    public static final String BANK = "BANK";
    public static final String PAYFAST = "PAYFAST";

    @Id
    private UUID id;

    private UUID businessId;
    private UUID changedBy;
    private String bankName;
    private String accountLast4;
    private boolean removed;
    private String kind;
    private String merchantId;
    private Instant createdAt;

    protected BankChange() {
    }

    public BankChange(UUID businessId, UUID changedBy, String bankName, String accountLast4, boolean removed) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.changedBy = changedBy;
        this.bankName = bankName;
        this.accountLast4 = accountLast4;
        this.removed = removed;
        this.kind = BANK;
        this.createdAt = Instant.now();
    }

    /** A change of the PayFast account customers pay by card. Only the (public) merchant id is kept. */
    public static BankChange payfast(UUID businessId, UUID changedBy, String merchantId, boolean removed) {
        BankChange c = new BankChange(businessId, changedBy, null, null, removed);
        c.kind = PAYFAST;
        c.merchantId = merchantId;
        return c;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public UUID getId() {
        return id;
    }

    public String getBankName() {
        return bankName;
    }

    public String getAccountLast4() {
        return accountLast4;
    }

    public boolean isRemoved() {
        return removed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
