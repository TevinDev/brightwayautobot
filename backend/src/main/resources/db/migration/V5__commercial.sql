-- V5: Commercial features (Phase 6): staff roles, plans, subscriptions, payments, support,
-- enquiries, feature flags, audit log.

-- ---- staff roles and two-factor secret ----
ALTER TABLE users ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER';
ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('CUSTOMER', 'SUPPORT', 'FINANCE', 'ADMIN'));
-- Base32 secret, encrypted at rest by the application. Required for every non-customer role.
ALTER TABLE users ADD COLUMN totp_secret VARCHAR(255);

-- A purchased domain waits for payment before it is registered.
ALTER TABLE domains DROP CONSTRAINT ck_domains_status;
ALTER TABLE domains ADD CONSTRAINT ck_domains_status
    CHECK (status IN ('AWAITING_PAYMENT', 'PENDING_VERIFICATION', 'ACTIVE', 'FAILED', 'REMOVED'));

-- ---- plans ----
CREATE TABLE subscription_plans (
    id          UUID PRIMARY KEY,
    code        VARCHAR(30)  NOT NULL UNIQUE,
    name        VARCHAR(80)  NOT NULL,
    description VARCHAR(255),
    features    JSONB NOT NULL DEFAULT '{}'::jsonb,
    highlights  JSONB NOT NULL DEFAULT '[]'::jsonb,
    sort_order  INT NOT NULL DEFAULT 0,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Prices are never edited. A change adds a row; the current price is the latest one already in effect.
CREATE TABLE plan_prices (
    id             UUID PRIMARY KEY,
    plan_id        UUID NOT NULL REFERENCES subscription_plans (id),
    price_cents    BIGINT NOT NULL CHECK (price_cents >= 0),
    currency       VARCHAR(3) NOT NULL DEFAULT 'ZAR',
    effective_from TIMESTAMPTZ NOT NULL,
    created_by     UUID,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_plan_prices_plan ON plan_prices (plan_id, effective_from DESC);

CREATE TABLE subscriptions (
    id                   UUID PRIMARY KEY,
    business_id          UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    plan_id              UUID NOT NULL REFERENCES subscription_plans (id),
    pending_plan_id      UUID REFERENCES subscription_plans (id),
    status               VARCHAR(20) NOT NULL,
    -- Price this customer pays. Kept when list prices change so existing customers are not affected.
    price_cents          BIGINT NOT NULL,
    started_at           TIMESTAMPTZ NOT NULL,
    current_period_start TIMESTAMPTZ NOT NULL,
    current_period_end   TIMESTAMPTZ NOT NULL,
    cancel_at_period_end BOOLEAN NOT NULL DEFAULT FALSE,
    cancelled_at         TIMESTAMPTZ,
    past_due_since       TIMESTAMPTZ,
    source               VARCHAR(20) NOT NULL DEFAULT 'SELF_SERVE',
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_subscriptions_status CHECK (status IN ('ACTIVE', 'PAST_DUE', 'EXPIRED'))
);
CREATE UNIQUE INDEX uq_subscriptions_live ON subscriptions (business_id) WHERE status IN ('ACTIVE', 'PAST_DUE');
CREATE INDEX ix_subscriptions_business ON subscriptions (business_id, created_at DESC);
CREATE INDEX ix_subscriptions_due ON subscriptions (status, current_period_end);

-- ---- payments (no card data is ever stored) ----
CREATE TABLE payments (
    id              UUID PRIMARY KEY,
    business_id     UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    purpose         VARCHAR(20) NOT NULL,
    plan_id         UUID REFERENCES subscription_plans (id),
    subscription_id UUID REFERENCES subscriptions (id),
    domain_id       UUID REFERENCES domains (id),
    amount_cents    BIGINT NOT NULL CHECK (amount_cents >= 0),
    currency        VARCHAR(3) NOT NULL DEFAULT 'ZAR',
    method          VARCHAR(20) NOT NULL,
    provider        VARCHAR(40) NOT NULL,
    provider_ref    VARCHAR(120),
    checkout_url    VARCHAR(500),
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    description     VARCHAR(255),
    idempotency_key VARCHAR(80),
    failure_reason  VARCHAR(255),
    paid_at         TIMESTAMPTZ,
    reconciled_by   UUID,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_payments_purpose CHECK (purpose IN ('SUBSCRIPTION', 'DOMAIN')),
    CONSTRAINT ck_payments_method CHECK (method IN ('PROVIDER', 'MANUAL_EFT')),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED'))
);
CREATE INDEX ix_payments_business ON payments (business_id, created_at DESC);
CREATE INDEX ix_payments_status ON payments (status, created_at DESC);
CREATE UNIQUE INDEX uq_payments_provider_ref ON payments (provider, provider_ref) WHERE provider_ref IS NOT NULL;
CREATE UNIQUE INDEX uq_payments_idempotency ON payments (business_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

-- ---- feature flags (staff-controlled availability) ----
CREATE TABLE feature_flags (
    flag_key    VARCHAR(60) PRIMARY KEY,
    enabled     BOOLEAN NOT NULL,
    description VARCHAR(255) NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---- support ----
CREATE TABLE faq_items (
    id         UUID PRIMARY KEY,
    question   VARCHAR(255) NOT NULL,
    answer     TEXT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    active     BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE support_requests (
    id          UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users (id),
    subject     VARCHAR(160) NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    assigned_to UUID REFERENCES users (id),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_support_status CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED'))
);
CREATE INDEX ix_support_business ON support_requests (business_id, created_at DESC);
CREATE INDEX ix_support_queue ON support_requests (status, created_at);

CREATE TABLE support_messages (
    id          UUID PRIMARY KEY,
    request_id  UUID NOT NULL REFERENCES support_requests (id) ON DELETE CASCADE,
    author_id   UUID NOT NULL REFERENCES users (id),
    from_staff  BOOLEAN NOT NULL,
    body        TEXT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_support_messages_request ON support_messages (request_id, created_at);

-- Messages sent through the contact form on a published website.
CREATE TABLE enquiries (
    id          UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    website_id  UUID NOT NULL REFERENCES websites (id) ON DELETE CASCADE,
    name        VARCHAR(120) NOT NULL,
    contact     VARCHAR(160) NOT NULL,
    message     VARCHAR(2000) NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'NEW',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_enquiries_status CHECK (status IN ('NEW', 'READ', 'REPLIED'))
);
CREATE INDEX ix_enquiries_business ON enquiries (business_id, created_at DESC);

-- ---- audit log: append-only and hash-chained ----
CREATE TABLE audit_logs (
    seq           BIGSERIAL PRIMARY KEY,
    id            UUID NOT NULL UNIQUE,
    actor_user_id UUID,
    actor_role    VARCHAR(20),
    action        VARCHAR(60) NOT NULL,
    target_type   VARCHAR(40),
    target_id     VARCHAR(64),
    detail        JSONB,
    ip            VARCHAR(64),
    created_at    TIMESTAMPTZ NOT NULL,
    prev_hash     CHAR(64) NOT NULL,
    hash          CHAR(64) NOT NULL
);
CREATE INDEX ix_audit_actor ON audit_logs (actor_user_id, created_at DESC);
CREATE INDEX ix_audit_target ON audit_logs (target_type, target_id);

CREATE FUNCTION audit_logs_append_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_append_only();

-- ---- seeds ----
INSERT INTO subscription_plans (id, code, name, description, features, highlights, sort_order) VALUES
('40000000-0000-0000-0000-000000000001', 'STARTER', 'Starter', 'Everything you need to get online',
 '{"publish":true,"custom_domain":false,"whatsapp":false,"extra_sections":false,"analytics":false,"seo":false,"ecommerce":false}',
 '["A simple website","A free Brightway website address","Basic designs","Your logo and colours"]', 1),
('40000000-0000-0000-0000-000000000002', 'BUSINESS', 'Business', 'Your own address and WhatsApp',
 '{"publish":true,"custom_domain":true,"whatsapp":true,"extra_sections":true,"analytics":false,"seo":false,"ecommerce":false}',
 '["Everything in Starter","Use your own website address","WhatsApp buttons on your website","Picture gallery and more sections"]', 2),
('40000000-0000-0000-0000-000000000003', 'PROFESSIONAL', 'Professional', 'Know how your website is doing',
 '{"publish":true,"custom_domain":true,"whatsapp":true,"extra_sections":true,"analytics":true,"seo":true,"ecommerce":false}',
 '["Everything in Business","See how many people visit","Search engine settings (coming soon)","More business tools (coming soon)"]', 3),
('40000000-0000-0000-0000-000000000004', 'ECOMMERCE', 'E-commerce', 'Sell products online',
 '{"publish":true,"custom_domain":true,"whatsapp":true,"extra_sections":true,"analytics":true,"seo":true,"ecommerce":true}',
 '["Everything in Professional","Product catalogue (coming soon)","Shopping cart (coming soon)","Order management (coming soon)"]', 4);

INSERT INTO plan_prices (id, plan_id, price_cents, effective_from) VALUES
('41000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000001',  9900, '2020-01-01T00:00:00Z'),
('41000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000002', 19900, '2020-01-01T00:00:00Z'),
('41000000-0000-0000-0000-000000000003', '40000000-0000-0000-0000-000000000003', 29900, '2020-01-01T00:00:00Z'),
('41000000-0000-0000-0000-000000000004', '40000000-0000-0000-0000-000000000004', 49900, '2020-01-01T00:00:00Z');

INSERT INTO feature_flags (flag_key, enabled, description) VALUES
('signups_open', TRUE,  'Allow new customers to register'),
('ecommerce',    FALSE, 'Sell the E-commerce plan (catalogue, cart and orders are not built yet)'),
('seo_settings', FALSE, 'Show search engine settings (not built yet)');

INSERT INTO faq_items (id, question, answer, sort_order) VALUES
('50000000-0000-0000-0000-000000000001', 'Do I need to know anything technical?', 'No. We ask simple questions and fill in your website for you. You change words and pictures by tapping on them.', 1),
('50000000-0000-0000-0000-000000000002', 'I do not have a logo. Can you help?', 'Yes. Choose "Create one for me" and pick a design, colours and lettering. You can download it any time.', 2),
('50000000-0000-0000-0000-000000000003', 'How do customers find my website?', 'You get a free Brightway address. Share the link on WhatsApp, Facebook or your business cards. On the Business plan you can use your own address, like mybusiness.co.za.', 3),
('50000000-0000-0000-0000-000000000004', 'How much does it cost?', 'Plans start at R99 per month and prices include VAT. You can change or cancel your plan any time. Cancelling takes effect at the end of the month you have paid for.', 4),
('50000000-0000-0000-0000-000000000005', 'Can I change my website after it is live?', 'Yes. Change anything and tap Publish when you are happy. Visitors only see your changes after you publish.', 5),
('50000000-0000-0000-0000-000000000006', 'I already own my website address. Can I use it?', 'Yes, on the Business plan or higher. We show you exactly what to add where you bought your address, and our team will help on WhatsApp if you get stuck.', 6),
('50000000-0000-0000-0000-000000000007', 'What happens if I miss a payment?', 'Your website stays online for 7 days while you sort it out. After that it is paused. Nothing is deleted, and it comes back as soon as you pay.', 7),
('50000000-0000-0000-0000-000000000008', 'Who owns my website address if I buy one through you?', 'You do. It is registered in your name, so you can always take it with you.', 8);
