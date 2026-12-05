-- V16: One row per AI website draft a business has used. The plan feature ai_site_drafts_per_month is
-- enforced by counting these rows for the current month; counting across all businesses for today gives
-- a global cost guard that also works when several instances run.

CREATE TABLE ai_site_drafts (
    id          UUID PRIMARY KEY,
    business_id UUID        NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_ai_site_drafts_business_month ON ai_site_drafts (business_id, created_at);
CREATE INDEX ix_ai_site_drafts_created ON ai_site_drafts (created_at);
