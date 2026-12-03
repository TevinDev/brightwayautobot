# 03 — Database Design & ERD

PostgreSQL 16. Flyway-migrated (`V<n>__description.sql`), one migration per logical change, never rewritten after merge. All PKs are UUIDs (generated in application via `UUID.randomUUID()` or DB `gen_random_uuid()` — decision: application-generated for portability).

## 1. ERD (textual)

```
users ──< business_members >── businesses ──┬── brand_profiles ──< brand_assets
                                           ├── subscriptions >── subscription_plans
                                           ├── websites ──┬── website_pages ──< page_sections
                                           │              ├──< website_published_versions
                                           │              ├──< website_plugins >── plugins
                                           │              ├── domains ──┬── domain_transactions
                                           │              └── website_analytics (daily aggregates)
                                           ├──< support_requests
                                           └──< enquiries (from site contact form)

logo_templates (global)      templates ──< template_versions (global)
payments >── subscriptions   audit_logs (standalone)
```

## 2. Tables

### users
| column | type | notes |
|---|---|---|
| id | uuid PK | |
| email | citext UNIQUE NOT NULL | lowercased |
| phone | varchar(20) UNIQUE | E.164, +27 |
| full_name | varchar(120) | |
| password_hash | varchar(255) | BCrypt (strength 12) |
| status | varchar(20) | ACTIVE / SUSPENDED / PENDING_VERIFICATION |
| email_verified_at, created_at, updated_at | timestamptz | |

### businesses (the tenant root)
id, name, category (enum), slug (UNIQUE, used for subdomain), whatsapp_number, description, status (ACTIVE/SUSPENDED), owner_id FK users, created_at, updated_at.

### business_members
id, business_id FK, user_id FK, role (OWNER, EDITOR, VIEWER), invited_by, created_at. UNIQUE(business_id, user_id).

### brand_profiles
id, business_id FK UNIQUE (one active profile per business), logo_asset_id (nullable), colour_palette (jsonb: primary, secondary, accent, neutral), font_heading, font_body, version int, created_by, timestamps. History via `brand_profile_versions` (id, profile_id, snapshot jsonb, created_at, created_by).

### brand_assets
id, business_id FK, asset_type (LOGO, IMAGE), storage_key, mime, width, height, size_bytes, created_at.

### logo_templates
id, code UNIQUE, name, category_affinity (varchar[] or FK to category), svg_template text (parameterised: `{{businessName}}`, `{{initials}}`, palette tokens), structure_type, is_active, created_at. Templates are global (Brightway-owned), not tenant data.

### subscription_plans
id, code UNIQUE (STARTER, BUSINESS, PROFESSIONAL, ECOMMERCE), name, price_cents int, currency (ZAR), features jsonb (feature-keyed map), is_active, effective_from. Pricing changes are new rows / effective-dated — never mutate history.

### subscriptions
id, business_id FK, plan_id FK, status (TRIAL, ACTIVE, PAST_DUE, CANCELLED, EXPIRED), started_at, current_period_start, current_period_end, cancelled_at, source (SELF_SERVE, ADMIN).

### templates / template_versions
templates: id, code UNIQUE, name, category_affinity, is_active. template_versions: id, template_id FK, version int, section_schema jsonb, default_palette, placeholder_content jsonb, published_at. UNIQUE(template_id, version).

### websites
id, business_id FK, template_version_id FK, name, subdomain (UNIQUE), status (DRAFT, PUBLISHED, SUSPENDED), published_version int (nullable), published_at, suspended_reason, created_at, updated_at.

### website_pages
id, website_id FK, is_home boolean, title, path, seo jsonb, sort_order. (MVP: typically 1–3 pages.)

### page_sections
id, page_id FK, section_type (enum: HERO, SERVICES, GALLERY, MENU, ABOUT, TESTIMONIALS, CONTACT, HOURS, LOCATION, WHATSAPP_CTA, CTA, TEXT, PRODUCTS), content jsonb (type-validated), sort_order, is_visible.

### website_published_versions
id, website_id FK, version int, snapshot jsonb (full render tree: pages, sections, brand tokens, assets resolution), published_by, published_at. UNIQUE(website_id, version).

### assets
id, business_id FK, storage_key, original_filename, mime, size_bytes, width, height, checksum, created_at. (brand_assets references these conceptually; decision: unify — brand_assets becomes a view or is merged; see note.)

### domains
id, business_id FK, website_id FK, domain (UNIQUE), type (SUBDOMAIN, CUSTOM), status (PENDING_VERIFICATION, VERIFYING, ACTIVE, FAILED, RELEASED), verification_token, registrar_ref, registered_through (BRIGHTWAY, CUSTOMER), registrant_email (the customer's — they remain legal registrant), connected_at, expires_at.

### domain_transactions
id, domain_id FK, type (PURCHASE, RENEW, TRANSFER, VERIFY), provider, request jsonb, response jsonb, status, created_at. (Provider data minimised; no registrar secrets stored.)

### domain_renewals
id, domain_id FK, period_start, period_end, cost_cents, status, invoice_ref.

### payments
id, business_id FK, subscription_id FK, amount_cents, currency, method (MANUAL_EFT, PROVIDER), provider_ref, status (PENDING, PAID, FAILED, REFUNDED), paid_at, reconciled_by (nullable, admin user), created_at. **No card data of any kind.**

### plugins / website_plugins
plugins: id, code UNIQUE, name, is_active. website_plugins: id, website_id FK, plugin_id FK, config jsonb, enabled. MVP seed: WHATSAPP_BUTTON, SIMPLE_ENQUIRY_FORM, VISITOR_COUNTER (analytics), SIMPLE_CATALOGUE.

### support_requests
id, business_id FK (nullable — pre-purchase questions), user_id FK (nullable), subject, message, channel (SELF_SERVE, WHATSAPP), status (OPEN, IN_PROGRESS, RESOLVED, CLOSED), assigned_to (admin user), resolution, created_at, updated_at. `support_messages` child table for thread.

### website_analytics
id, website_id FK, date, path, views int, visits int, UNIQUE(website_id, date, path). Raw events (optional `analytics_events` table with sampling) — decision: aggregate-only for MVP, no per-visitor personal data (POPIA-minimising).

### audit_logs
id, actor_user_id, actor_role, action (e.g. ADMIN_SUSPEND_WEBSITE), target_type, target_id, before jsonb, after jsonb, ip, created_at. Append-only (REVOKE UPDATE/DELETE via Flyway grant script).

### enquiries (website contact form)
id, business_id FK, website_id FK, name, contact, message, status (NEW, READ, REPLIED), created_at. Contact form is public-write with rate limiting and captcha-class protection.

## 3. Indexes (beyond PKs/FKs)

- users(email), users(phone) — unique.
- businesses(slug) unique; businesses(owner_id).
- business_members(user_id), (business_id, user_id) unique.
- websites(subdomain) unique; websites(business_id).
- website_pages(website_id); page_sections(page_id, sort_order).
- domains(domain) unique; domains(business_id), domains(status).
- subscriptions(business_id, status); payments(business_id, created_at desc).
- website_published_versions(website_id, version) unique.
- support_requests(status, assigned_to); audit_logs(actor_user_id, created_at desc), audit_logs(target_type, target_id).
- website_analytics(website_id, date) — covering for dashboard queries.
- enquiries(business_id, created_at desc).

## 4. Tenant isolation in schema

Every tenant table above has `business_id NOT NULL REFERENCES businesses(id)` (exception: users, plans, templates, plugins, audit_logs, support pre-purchase). Postgres row-level security is **not** used in MVP (single app, filter at JPA/service layer + ArchUnit + test suite); revisit RLS as defense-in-depth in Phase 2 stretch (noted as risk R-6).

## 5. Migration plan (Flyway)

- V1: extensions (citext, pgcrypto), users, businesses, business_members.
- V2: assets, brand_profiles, brand_assets, logo_templates.
- V3: templates, template_versions, websites, pages, sections, published versions.
- V4: domains, transactions, renewals.
- V5: plans, subscriptions, payments.
- V6: plugins, website_plugins, support, enquiries, analytics, audit.
- V7: seed data (plans, categories, plugins, initial logo templates).
- Each subsequent change = V8+ appended.

## 6. Data lifecycle (POPIA)

- Account deletion = anonymise user row, keep business/website for 30-day grace, then hard-delete tenant cascade on written request.
- Enquiry contact details retained 12 months, then purged.
- Backups 30-day retention (NFR-7).
- Export: business can request a copy of their data (JSON bundle) — build as admin-assisted in MVP.
