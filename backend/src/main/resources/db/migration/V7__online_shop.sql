-- V7: Online shop (E-commerce plan). Shoppers order on the business's website and pay the business
-- directly: EFT into the owner's own bank account, or cash on collection/delivery. Brightway never
-- handles the money and stores no card data.

-- One row per business that has opened its shop settings.
CREATE TABLE shop_settings (
    business_id          UUID PRIMARY KEY REFERENCES businesses (id) ON DELETE CASCADE,
    enabled              BOOLEAN NOT NULL DEFAULT FALSE,
    collection_enabled   BOOLEAN NOT NULL DEFAULT TRUE,
    collection_note      VARCHAR(240),
    delivery_enabled     BOOLEAN NOT NULL DEFAULT FALSE,
    delivery_fee_cents   BIGINT NOT NULL DEFAULT 0 CHECK (delivery_fee_cents >= 0),
    delivery_note        VARCHAR(240),
    min_order_cents      BIGINT NOT NULL DEFAULT 0 CHECK (min_order_cents >= 0),
    eft_enabled          BOOLEAN NOT NULL DEFAULT TRUE,
    cash_enabled         BOOLEAN NOT NULL DEFAULT FALSE,
    -- Bank details. Holder name and account number are encrypted by the application (AES-256-GCM).
    bank_name            VARCHAR(80),
    bank_account_holder  TEXT,
    bank_account_number  TEXT,
    bank_account_last4   VARCHAR(4),
    bank_branch_code     VARCHAR(10),
    bank_account_type    VARCHAR(20),
    bank_updated_at      TIMESTAMPTZ,
    last_order_number    INT NOT NULL DEFAULT 1000,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_shop_account_type CHECK (bank_account_type IS NULL
        OR bank_account_type IN ('CHEQUE', 'SAVINGS', 'TRANSMISSION', 'BUSINESS'))
);

-- Every change of bank details, so a diverted account can be traced. Never updated or deleted.
CREATE TABLE shop_bank_changes (
    id            UUID PRIMARY KEY,
    business_id   UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    changed_by    UUID NOT NULL REFERENCES users (id),
    bank_name     VARCHAR(80),
    account_last4 VARCHAR(4),
    removed       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_shop_bank_changes_business ON shop_bank_changes (business_id, created_at DESC);

CREATE TABLE products (
    id              UUID PRIMARY KEY,
    business_id     UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    name            VARCHAR(120) NOT NULL,
    description     VARCHAR(1000),
    category        VARCHAR(60),
    price_cents     BIGINT NOT NULL CHECK (price_cents >= 0),
    image_asset_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    in_stock        BOOLEAN NOT NULL DEFAULT TRUE,
    removed         BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order      INT NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_products_business ON products (business_id, removed, sort_order);

CREATE TABLE shop_orders (
    id                    UUID PRIMARY KEY,
    business_id           UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    order_number          INT NOT NULL,
    -- Unguessable token that lets the shopper see their own confirmation page.
    public_token          VARCHAR(64) NOT NULL UNIQUE,
    status                VARCHAR(20) NOT NULL DEFAULT 'NEW',
    customer_name         VARCHAR(120) NOT NULL,
    customer_phone        VARCHAR(20) NOT NULL,
    customer_email        VARCHAR(255),
    fulfilment            VARCHAR(20) NOT NULL,
    delivery_address      VARCHAR(500),
    note                  VARCHAR(500),
    payment_method        VARCHAR(20) NOT NULL,
    subtotal_cents        BIGINT NOT NULL CHECK (subtotal_cents >= 0),
    delivery_cents        BIGINT NOT NULL DEFAULT 0 CHECK (delivery_cents >= 0),
    total_cents           BIGINT NOT NULL CHECK (total_cents >= 0),
    -- The bank details shown to this shopper at the time of ordering (encrypted JSON).
    payment_instructions  TEXT,
    idempotency_key       VARCHAR(80),
    paid_at               TIMESTAMPTZ,
    cancelled_at          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_shop_orders_number UNIQUE (business_id, order_number),
    CONSTRAINT ck_shop_orders_status CHECK (status IN ('NEW', 'PAID', 'READY', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_shop_orders_fulfilment CHECK (fulfilment IN ('COLLECTION', 'DELIVERY')),
    CONSTRAINT ck_shop_orders_payment CHECK (payment_method IN ('EFT', 'CASH'))
);
CREATE INDEX ix_shop_orders_business ON shop_orders (business_id, created_at DESC);
CREATE INDEX ix_shop_orders_status ON shop_orders (business_id, status);
CREATE UNIQUE INDEX uq_shop_orders_idempotency ON shop_orders (business_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE TABLE shop_order_items (
    id               UUID PRIMARY KEY,
    order_id         UUID NOT NULL REFERENCES shop_orders (id) ON DELETE CASCADE,
    product_id       UUID REFERENCES products (id) ON DELETE SET NULL,
    name             VARCHAR(120) NOT NULL,
    unit_price_cents BIGINT NOT NULL CHECK (unit_price_cents >= 0),
    quantity         INT NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    line_total_cents BIGINT NOT NULL CHECK (line_total_cents >= 0),
    sort_order       INT NOT NULL DEFAULT 0
);
CREATE INDEX ix_shop_order_items_order ON shop_order_items (order_id, sort_order);

-- The shop is now built: drop "coming soon" from the E-commerce plan.
UPDATE subscription_plans
   SET highlights = '["Everything in Professional","Your own online shop","Customers pay straight into your bank account","Order management"]'::jsonb
 WHERE code = 'ECOMMERCE';
UPDATE feature_flags
   SET description = 'Sell the E-commerce plan (online shop with EFT to the owner''s own bank account)'
 WHERE flag_key = 'ecommerce';
