-- V2: Brand Starter (Phase 3)
-- assets: tenant-scoped stored files. storage_key namespaced: businesses/{businessId}/...

CREATE TABLE assets (
    id                UUID PRIMARY KEY,
    business_id       UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    storage_key       VARCHAR(512) NOT NULL,
    original_filename VARCHAR(255),
    mime              VARCHAR(100) NOT NULL,
    size_bytes        BIGINT NOT NULL,
    checksum          VARCHAR(64),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_assets_business ON assets (business_id);
CREATE UNIQUE INDEX uq_assets_storage_key ON assets (storage_key);

CREATE TABLE brand_profiles (
    id             UUID PRIMARY KEY,
    business_id    UUID NOT NULL UNIQUE REFERENCES businesses (id) ON DELETE CASCADE,
    logo_asset_id  UUID REFERENCES assets (id) ON DELETE SET NULL,
    palette_id     VARCHAR(40) NOT NULL,
    font_id        VARCHAR(40) NOT NULL,
    template_code  VARCHAR(60),
    version        INT NOT NULL DEFAULT 1,
    created_by     UUID,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE brand_profile_versions (
    id             UUID PRIMARY KEY,
    profile_id     UUID NOT NULL REFERENCES brand_profiles (id) ON DELETE CASCADE,
    version        INT NOT NULL,
    snapshot       JSONB NOT NULL,
    created_by     UUID,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (profile_id, version)
);

-- Global (Brightway-owned) editable vector logo templates.
CREATE TABLE logo_templates (
    id             UUID PRIMARY KEY,
    code           VARCHAR(60) NOT NULL UNIQUE,
    name           VARCHAR(120) NOT NULL,
    categories     VARCHAR(160) NOT NULL DEFAULT 'ALL',
    structure      VARCHAR(40) NOT NULL,
    svg_template   TEXT NOT NULL,
    is_active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Seeds: 9 templates. Tokens: {NAME} {INITIALS} {P} {S} {A} {INK} {FONTSIZE} {FAMILY}
INSERT INTO logo_templates (id, code, name, categories, structure, svg_template) VALUES
('10000000-0000-0000-0000-000000000001', 'mono_circle', 'Circle monogram', 'ALL', 'MONOGRAM',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><circle cx="90" cy="80" r="62" fill="{P}"/><text x="90" y="102" font-family="{FAMILY}" font-size="56" font-weight="700" fill="#ffffff" text-anchor="middle">{INITIALS}</text><text x="180" y="94" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="700" fill="{INK}">{NAME}</text><rect x="180" y="108" width="130" height="6" rx="3" fill="{A}"/></svg>$svg$),
('10000000-0000-0000-0000-000000000002', 'mono_shield', 'Shield badge', 'PLUMBING,ELECTRICAL,CONSTRUCTION,PROFESSIONAL', 'BADGE',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><path d="M90 18 L146 38 V86 C146 116 118 138 90 146 C62 138 34 116 34 86 V38 Z" fill="{P}"/><text x="90" y="92" font-family="{FAMILY}" font-size="48" font-weight="800" fill="#ffffff" text-anchor="middle">{INITIALS}</text><text x="170" y="94" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="700" fill="{INK}">{NAME}</text><text x="170" y="122" font-family="{FAMILY}" font-size="20" fill="{S}">EST. TRUSTED SERVICE</text></svg>$svg$),
('10000000-0000-0000-0000-000000000003', 'wordmark_underline', 'Clean wordmark', 'CONSULTING,PROFESSIONAL,STARTUP,FREELANCER', 'WORDMARK',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><text x="60" y="88" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="800" fill="{P}">{NAME}</text><rect x="60" y="104" width="360" height="8" rx="4" fill="{A}"/></svg>$svg$),
('10000000-0000-0000-0000-000000000004', 'stacked_block', 'Stacked block', 'SALON,BEAUTY,CLOTHING,RETAIL', 'STACKED',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><rect x="40" y="24" width="440" height="112" rx="18" fill="{S}"/><text x="260" y="76" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="800" fill="#ffffff" text-anchor="middle">{NAME}</text><text x="260" y="112" font-family="{FAMILY}" font-size="22" letter-spacing="8" fill="{A}" text-anchor="middle">STUDIO</text></svg>$svg$),
('10000000-0000-0000-0000-000000000005', 'badge_rounded', 'Rounded badge', 'FOOD,RESTAURANT,RETAIL,OTHER', 'BADGE',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><rect x="30" y="30" width="100" height="100" rx="24" fill="{P}"/><text x="80" y="98" font-family="{FAMILY}" font-size="44" font-weight="800" fill="#ffffff" text-anchor="middle">{INITIALS}</text><text x="160" y="88" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="700" fill="{INK}">{NAME}</text><text x="160" y="114" font-family="{FAMILY}" font-size="20" fill="{S}">FRESH · LOCAL · LOVED</text></svg>$svg$),
('10000000-0000-0000-0000-000000000006', 'script_accent', 'Script accent', 'SALON,BEAUTY,CLOTHING,FOOD', 'SCRIPT',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><text x="60" y="96" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="400" fill="{P}">{NAME}</text><circle cx="448" cy="76" r="14" fill="{A}"/><rect x="60" y="118" width="240" height="4" rx="2" fill="{S}"/></svg>$svg$),
('10000000-0000-0000-0000-000000000007', 'initials_hex', 'Hexagon monogram', 'STARTUP,TECH,CONSULTING', 'MONOGRAM',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><path d="M90 26 L134 51 V101 L90 126 L46 101 V51 Z" fill="{P}"/><text x="90" y="92" font-family="{FAMILY}" font-size="46" font-weight="800" fill="{A}" text-anchor="middle">{INITIALS}</text><text x="170" y="94" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="700" fill="{INK}">{NAME}</text></svg>$svg$),
('10000000-0000-0000-0000-000000000008', 'name_left_bar', 'Bold bar', 'ELECTRICAL,CONSTRUCTION,PLUMBING', 'BAR',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><rect x="60" y="30" width="18" height="100" rx="9" fill="{A}"/><text x="100" y="96" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="800" fill="{INK}">{NAME}</text><text x="100" y="124" font-family="{FAMILY}" font-size="20" fill="{P}">24/7 · PROFESSIONAL</text></svg>$svg$),
('10000000-0000-0000-0000-000000000009', 'ribbon_circle', 'Ribbon ring', 'RESTAURANT,FOOD,BEAUTY', 'RIBBON',
 $svg$<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 520 160" width="520" height="160" role="img" aria-label="{NAME}"><circle cx="100" cy="80" r="64" fill="{S}"/><circle cx="100" cy="80" r="52" fill="none" stroke="{A}" stroke-width="2" stroke-dasharray="4 4"/><text x="100" y="94" font-family="{FAMILY}" font-size="44" font-weight="800" fill="#ffffff" text-anchor="middle">{INITIALS}</text><text x="190" y="88" font-family="{FAMILY}" font-size="{FONTSIZE}" font-weight="700" fill="{INK}">{NAME}</text><text x="190" y="114" font-family="{FAMILY}" font-size="20" fill="{P}">MADE WITH CARE</text></svg>$svg$);
