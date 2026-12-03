-- V3: Website engine (Phase 4)

CREATE TABLE templates (
    id          UUID PRIMARY KEY,
    code        VARCHAR(60)  NOT NULL UNIQUE,
    name        VARCHAR(120) NOT NULL,
    categories  VARCHAR(200) NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Versioned section layouts. A website pins one version; upgrades are opt-in (later phase).
CREATE TABLE template_versions (
    id           UUID PRIMARY KEY,
    template_id  UUID NOT NULL REFERENCES templates (id),
    version      INT  NOT NULL,
    layout       JSONB NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_template_version UNIQUE (template_id, version)
);

CREATE TABLE websites (
    id                   UUID PRIMARY KEY,
    business_id          UUID NOT NULL UNIQUE REFERENCES businesses (id) ON DELETE CASCADE,
    template_version_id  UUID NOT NULL REFERENCES template_versions (id),
    subdomain            VARCHAR(40) NOT NULL UNIQUE,
    status               VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    published_version    INT,
    published_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_websites_status CHECK (status IN ('DRAFT', 'PUBLISHED'))
);

CREATE TABLE website_pages (
    id          UUID PRIMARY KEY,
    website_id  UUID NOT NULL REFERENCES websites (id) ON DELETE CASCADE,
    path        VARCHAR(120) NOT NULL,
    title       VARCHAR(160) NOT NULL,
    sort_order  INT NOT NULL DEFAULT 0,
    CONSTRAINT uq_website_page_path UNIQUE (website_id, path)
);

CREATE TABLE page_sections (
    id            UUID PRIMARY KEY,
    page_id       UUID NOT NULL REFERENCES website_pages (id) ON DELETE CASCADE,
    section_type  VARCHAR(40) NOT NULL,
    content       JSONB NOT NULL DEFAULT '{}'::jsonb,
    sort_order    INT NOT NULL,
    visible       BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_page_sections_type CHECK (section_type IN
        ('HERO', 'ABOUT', 'SERVICES', 'GALLERY', 'HOURS', 'LOCATION', 'CONTACT', 'WHATSAPP_CTA'))
);
CREATE INDEX ix_page_sections_page ON page_sections (page_id, sort_order);

-- Immutable published snapshots. The public site only ever reads these.
CREATE TABLE website_published_versions (
    id           UUID PRIMARY KEY,
    website_id   UUID NOT NULL REFERENCES websites (id) ON DELETE CASCADE,
    version      INT  NOT NULL,
    snapshot     JSONB NOT NULL,
    published_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_published_version UNIQUE (website_id, version)
);

-- Seed: six templates (Phase 4 initial set).
INSERT INTO templates (id, code, name, categories) VALUES
('20000000-0000-0000-0000-000000000001', 'service-business',      'Service business',      'PLUMBING,ELECTRICAL,CONSTRUCTION,OTHER'),
('20000000-0000-0000-0000-000000000002', 'salon-beauty',          'Salon & beauty',        'SALON,BEAUTY'),
('20000000-0000-0000-0000-000000000003', 'restaurant',            'Restaurant',            'RESTAURANT,FOOD'),
('20000000-0000-0000-0000-000000000004', 'retail-clothing',       'Retail & clothing',     'CLOTHING,RETAIL'),
('20000000-0000-0000-0000-000000000005', 'professional-services', 'Professional services',  'CONSULTING,PROFESSIONAL,FREELANCER'),
('20000000-0000-0000-0000-000000000006', 'startup-corporate',     'Startup & corporate',   'STARTUP');

INSERT INTO template_versions (id, template_id, version, layout) VALUES
('30000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 1,
 '[{"type":"HERO","visible":true},{"type":"ABOUT","visible":true},{"type":"SERVICES","visible":true},{"type":"LOCATION","visible":true},{"type":"HOURS","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"CONTACT","visible":true}]'),
('30000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000002', 1,
 '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"GALLERY","visible":true},{"type":"HOURS","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
('30000000-0000-0000-0000-000000000003', '20000000-0000-0000-0000-000000000003', 1,
 '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"GALLERY","visible":true},{"type":"HOURS","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
('30000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000004', 1,
 '[{"type":"HERO","visible":true},{"type":"GALLERY","visible":true},{"type":"SERVICES","visible":true},{"type":"ABOUT","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"CONTACT","visible":true}]'),
('30000000-0000-0000-0000-000000000005', '20000000-0000-0000-0000-000000000005', 1,
 '[{"type":"HERO","visible":true},{"type":"ABOUT","visible":true},{"type":"SERVICES","visible":true},{"type":"HOURS","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
('30000000-0000-0000-0000-000000000006', '20000000-0000-0000-0000-000000000006', 1,
 '[{"type":"HERO","visible":true},{"type":"ABOUT","visible":true},{"type":"SERVICES","visible":true},{"type":"GALLERY","visible":true},{"type":"CONTACT","visible":true}]');
