package za.co.brightway.platform.shop.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A business's shop: whether it is open, how orders are fulfilled and paid, and the owner's own bank
 * account for EFT. Holder name and account number are stored encrypted (see FieldCipher); this entity
 * only ever holds the encrypted form.
 */
@Entity
@Table(name = "shop_settings")
public class ShopSettings {

    @Id
    private UUID businessId;

    private boolean enabled;
    private boolean collectionEnabled;
    private String collectionNote;
    private boolean deliveryEnabled;
    private long deliveryFeeCents;
    private String deliveryNote;
    private long minOrderCents;
    private boolean eftEnabled;
    private boolean cashEnabled;

    private String bankName;
    private String bankAccountHolder;
    private String bankAccountNumber;
    private String bankAccountLast4;
    private String bankBranchCode;
    private String bankAccountType;
    private Instant bankUpdatedAt;

    private boolean cardEnabled;
    private String payfastMerchantId;
    private String payfastMerchantKey;
    private String payfastPassphrase;
    private Instant payfastUpdatedAt;

    private int lastOrderNumber;
    private Instant updatedAt;

    protected ShopSettings() {
    }

    public static ShopSettings defaults(UUID businessId) {
        ShopSettings s = new ShopSettings();
        s.businessId = businessId;
        s.enabled = false;
        s.collectionEnabled = true;
        s.deliveryEnabled = false;
        s.eftEnabled = true;
        s.cashEnabled = false;
        s.lastOrderNumber = 1000;
        s.updatedAt = Instant.now();
        return s;
    }

    public void update(boolean collectionEnabled, String collectionNote, boolean deliveryEnabled, long deliveryFeeCents,
                       String deliveryNote, long minOrderCents, boolean eftEnabled, boolean cashEnabled) {
        this.collectionEnabled = collectionEnabled;
        this.collectionNote = collectionNote;
        this.deliveryEnabled = deliveryEnabled;
        this.deliveryFeeCents = deliveryFeeCents;
        this.deliveryNote = deliveryNote;
        this.minOrderCents = minOrderCents;
        this.eftEnabled = eftEnabled;
        this.cashEnabled = cashEnabled;
        this.updatedAt = Instant.now();
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = Instant.now();
    }

    public void changeBank(String bankName, String encryptedHolder, String encryptedNumber, String last4,
                           String branchCode, String accountType) {
        this.bankName = bankName;
        this.bankAccountHolder = encryptedHolder;
        this.bankAccountNumber = encryptedNumber;
        this.bankAccountLast4 = last4;
        this.bankBranchCode = branchCode;
        this.bankAccountType = accountType;
        this.bankUpdatedAt = Instant.now();
        this.updatedAt = this.bankUpdatedAt;
    }

    public void removeBank() {
        changeBank(null, null, null, null, null, null);
        this.eftEnabled = false;
    }

    public void setCardEnabled(boolean cardEnabled) {
        this.cardEnabled = cardEnabled;
        this.updatedAt = Instant.now();
    }

    /** Key and passphrase arrive already encrypted. */
    public void changePayfast(String merchantId, String encryptedKey, String encryptedPassphrase) {
        this.payfastMerchantId = merchantId;
        this.payfastMerchantKey = encryptedKey;
        this.payfastPassphrase = encryptedPassphrase;
        this.payfastUpdatedAt = Instant.now();
        this.updatedAt = this.payfastUpdatedAt;
    }

    public void removePayfast() {
        changePayfast(null, null, null);
        this.cardEnabled = false;
    }

    public boolean hasPayfast() {
        return payfastMerchantId != null && payfastMerchantKey != null && payfastPassphrase != null;
    }

    public String getPayfastMerchantId() {
        return payfastMerchantId;
    }

    public String getPayfastMerchantKey() {
        return payfastMerchantKey;
    }

    public String getPayfastPassphrase() {
        return payfastPassphrase;
    }

    public Instant getPayfastUpdatedAt() {
        return payfastUpdatedAt;
    }

    public boolean isCardEnabled() {
        return cardEnabled;
    }

    /** Reserves the next order number. Callers must hold a write lock on this row. */
    public int nextOrderNumber() {
        this.lastOrderNumber += 1;
        return this.lastOrderNumber;
    }

    public boolean hasBank() {
        return bankAccountNumber != null;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isCollectionEnabled() {
        return collectionEnabled;
    }

    public String getCollectionNote() {
        return collectionNote;
    }

    public boolean isDeliveryEnabled() {
        return deliveryEnabled;
    }

    public long getDeliveryFeeCents() {
        return deliveryFeeCents;
    }

    public String getDeliveryNote() {
        return deliveryNote;
    }

    public long getMinOrderCents() {
        return minOrderCents;
    }

    public boolean isEftEnabled() {
        return eftEnabled;
    }

    public boolean isCashEnabled() {
        return cashEnabled;
    }

    public String getBankName() {
        return bankName;
    }

    public String getBankAccountHolder() {
        return bankAccountHolder;
    }

    public String getBankAccountNumber() {
        return bankAccountNumber;
    }

    public String getBankAccountLast4() {
        return bankAccountLast4;
    }

    public String getBankBranchCode() {
        return bankBranchCode;
    }

    public String getBankAccountType() {
        return bankAccountType;
    }

    public Instant getBankUpdatedAt() {
        return bankUpdatedAt;
    }
}
