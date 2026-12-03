-- V4: Publishing (Phase 5): domains, registrar transactions, renewals, visitor analytics, suspension.

-- Suspension is separate from DRAFT/PUBLISHED so a reinstated site returns to its previous state.
ALTER TABLE websites ADD COLUMN suspended_at TIMESTAMPTZ;
ALTER TABLE websites ADD COLUMN suspended_reason VARCHAR(255);

CREATE TABLE domains (
    id                  UUID PRIMARY KEY,
    business_id         UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    website_id          UUID NOT NULL REFERENCES websites (id) ON DELETE CASCADE,
    domain              VARCHAR(253) NOT NULL,
    origin              VARCHAR(20)  NOT NULL,
    status              VARCHAR(30)  NOT NULL,
    verification_token   VARCHAR(64),
    registrar_ref       VARCHAR(120),
    -- The customer is always the legal registrant of a purchased domain.
    registrant_name     VARCHAR(160),
    registrant_email    VARCHAR(255),
    verified_at         TIMESTAMPTZ,
    expires_at          TIMESTAMPTZ,
    last_checked_at     TIMESTAMPTZ,
    failure_reason      VARCHAR(255),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_domains_origin CHECK (origin IN ('CONNECTED', 'PURCHASED')),
    CONSTRAINT ck_domains_status CHECK (status IN ('PENDING_VERIFICATION', 'ACTIVE', 'FAILED', 'REMOVED'))
);
-- A domain can belong to one live website at a time; removed rows free the name.
CREATE UNIQUE INDEX uq_domains_live ON domains (domain) WHERE status <> 'REMOVED';
CREATE INDEX ix_domains_business ON domains (business_id);
CREATE INDEX ix_domains_status ON domains (status);

CREATE TABLE domain_transactions (
    id          UUID PRIMARY KEY,
    domain_id   UUID NOT NULL REFERENCES domains (id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    type        VARCHAR(20) NOT NULL,
    provider    VARCHAR(60) NOT NULL,
    status      VARCHAR(20) NOT NULL,
    detail      JSONB,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_domain_tx_type CHECK (type IN ('CONNECT', 'PURCHASE', 'VERIFY', 'REMOVE'))
);
CREATE INDEX ix_domain_tx_domain ON domain_transactions (domain_id, created_at DESC);

CREATE TABLE domain_renewals (
    id            UUID PRIMARY KEY,
    domain_id     UUID NOT NULL REFERENCES domains (id) ON DELETE CASCADE,
    period_start  TIMESTAMPTZ NOT NULL,
    period_end    TIMESTAMPTZ NOT NULL,
    cost_cents    BIGINT NOT NULL,
    currency      VARCHAR(3) NOT NULL DEFAULT 'ZAR',
    status        VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_domain_renewal_status CHECK (status IN ('PENDING', 'PAID', 'FAILED'))
);
CREATE INDEX ix_domain_renewals_domain ON domain_renewals (domain_id);

-- Daily page-view counts per page. No visitor identifiers are stored (POPIA-minimising).
CREATE TABLE website_analytics (
    id          UUID PRIMARY KEY,
    website_id  UUID NOT NULL REFERENCES websites (id) ON DELETE CASCADE,
    day         DATE NOT NULL,
    path        VARCHAR(200) NOT NULL,
    views       INT NOT NULL DEFAULT 0,
    CONSTRAINT uq_website_analytics UNIQUE (website_id, day, path)
);
CREATE INDEX ix_website_analytics_site_day ON website_analytics (website_id, day);
