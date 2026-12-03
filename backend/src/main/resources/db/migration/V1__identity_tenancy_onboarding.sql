-- V1: identity, tenancy, onboarding (Phase 2 Foundation)
-- UUIDs are application-generated. Email uniqueness via lower(email).

CREATE TABLE users (
    id              UUID PRIMARY KEY,
    email           VARCHAR(255) NOT NULL,
    phone           VARCHAR(20),
    full_name       VARCHAR(120) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING_VERIFICATION',
    email_verified_at TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_users_status CHECK (status IN ('PENDING_VERIFICATION','ACTIVE','SUSPENDED'))
);
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));
CREATE INDEX ix_users_phone ON users (phone);

CREATE TABLE email_tokens (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash   VARCHAR(255) NOT NULL UNIQUE,
    purpose      VARCHAR(30)  NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    used_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_email_tokens_purpose CHECK (purpose IN ('EMAIL_VERIFICATION','PASSWORD_RESET'))
);
CREATE INDEX ix_email_tokens_user ON email_tokens (user_id);

CREATE TABLE refresh_tokens (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash   VARCHAR(255) NOT NULL UNIQUE,
    family_id    UUID NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    revoked_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE businesses (
    id                UUID PRIMARY KEY,
    name              VARCHAR(120) NOT NULL,
    category          VARCHAR(40)  NOT NULL,
    description       TEXT,
    whatsapp_number   VARCHAR(20),
    phone_number      VARCHAR(20),
    email             VARCHAR(255),
    area_served       VARCHAR(160),
    opening_hours     JSONB,
    status            VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    owner_user_id     UUID NOT NULL REFERENCES users (id),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_businesses_status CHECK (status IN ('ACTIVE','SUSPENDED','CLOSED')),
    CONSTRAINT ck_businesses_category CHECK (category IN
        ('SALON','BEAUTY','PLUMBING','ELECTRICAL','CONSTRUCTION','RESTAURANT','FOOD',
         'CLOTHING','RETAIL','CONSULTING','PROFESSIONAL','STARTUP','FREELANCER','OTHER'))
);

CREATE TABLE business_members (
    id           UUID PRIMARY KEY,
    business_id  UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role         VARCHAR(20) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_business_members UNIQUE (business_id, user_id),
    CONSTRAINT ck_business_members_role CHECK (role IN ('OWNER','EDITOR','VIEWER'))
);
CREATE INDEX ix_business_members_user ON business_members (user_id);

CREATE TABLE onboarding_states (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    current_step VARCHAR(40) NOT NULL DEFAULT 'BUSINESS_DETAILS',
    step_data    JSONB NOT NULL DEFAULT '{}'::jsonb,
    completed    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
