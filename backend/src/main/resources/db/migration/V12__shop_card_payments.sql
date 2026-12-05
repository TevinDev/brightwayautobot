-- V12: Card and instant-EFT payments in the online shop through the owner's own PayFast account.
-- The shopper pays PayFast, PayFast pays the owner. Brightway never handles the money. The owner's
-- merchant key and passphrase are encrypted by the application (AES-256-GCM); the merchant id is not secret.

ALTER TABLE shop_settings
    ADD COLUMN card_enabled          BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN payfast_merchant_id   VARCHAR(20),
    ADD COLUMN payfast_merchant_key  TEXT,
    ADD COLUMN payfast_passphrase    TEXT,
    ADD COLUMN payfast_updated_at    TIMESTAMPTZ;

ALTER TABLE shop_orders DROP CONSTRAINT ck_shop_orders_payment;
ALTER TABLE shop_orders ADD CONSTRAINT ck_shop_orders_payment CHECK (payment_method IN ('EFT', 'CASH', 'CARD'));
-- PayFast's own payment number, kept so a payment can be found in the owner's PayFast dashboard.
ALTER TABLE shop_orders ADD COLUMN payfast_payment_id VARCHAR(40);

-- Every change of PayFast details, like bank changes: so a diverted account can be traced.
ALTER TABLE shop_bank_changes ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'BANK';
ALTER TABLE shop_bank_changes ADD CONSTRAINT ck_shop_bank_changes_kind CHECK (kind IN ('BANK', 'PAYFAST'));
ALTER TABLE shop_bank_changes ADD COLUMN merchant_id VARCHAR(20);
