# 09 — Implementation Log & Decisions

## Phase 2 — Foundation (complete)

**Environment notes (this dev box):**
- No Docker (no sudo). Local DB is a user-owned Postgres 18 cluster on port 5433 (`scripts/devdb.sh`); system Postgres 14 occupies 5432.
- JDK 21 (Temurin) installed under `~/tools/jdk-21*` — `sudo apt install openjdk-21` unavailable.
- Integration tests run against a real Postgres (`brightway_it`), not Testcontainers, for the same reason.

**What was built:**
- Flyway V1: users, email_tokens, refresh_tokens, businesses, business_members, onboarding_states.
- Auth: single-screen registration (account + business + onboarding state in one transaction), email verification (hash-stored tokens, 24h), login (BCrypt-12), JWT access (15 min) + rotating refresh tokens (7d, family revocation on reuse), password reset, in-memory auth rate limiter (10/min).
- Tenancy: `TenantAccess` resolves membership from the security context; foreign-business requests return 404 (anti-enumeration). VIEWER role blocked from writes.
- Onboarding: server-side step state, save/resume, linear advancement.
- Business profile: GET/PUT with ownership enforcement.
- Frontend: Next.js 14 + TS, plain-CSS design system (48px touch targets), landing, register, verify-email, login, dashboard, onboarding (step 1 functional; later steps hold the place for Phase 3/4). Access token in memory; refresh via httpOnly cookie with silent re-auth.
- Tests: 5 unit (phone normalisation), 4 ArchUnit (module boundaries — caught and fixed a real violation: SecurityConfig moved from shared into identity), 4 integration (full journey, cross-tenant 404 isolation, unauth 401, bad phone 400). All green; `mvn verify` exits 0. Frontend `next build` (lint + typecheck) green.

**Verification evidence:**
- Live run: register → console-mail token → verify → login → /me → onboarding step save → business PUT/GET all behave as specified. CORS preflight from :3000 to :8080 returns 200 with credentials.

**Decisions (additions to ADR list):**
- ADR-7: Refresh tokens are DB-persisted, hashed with SHA-256, family-revoked on reuse.
- ADR-8: Dev database on port 5433 (user-owned cluster) when Docker is unavailable; Compose file remains the canonical stack.
- ADR-9: Mock mail = console logger, explicitly labelled dev/test only.
- ADR-10: MeController lives in the onboarding module (composition endpoint), keeping identity a leaf module.

**Known gaps carried forward:**
- Login response should include user + businesses directly (currently a second `/me` call).
- Draft-resume on frontend only restores step 1 fields (only step implemented so far).
- Playwright e2e and CI pipeline deferred to Phase 4/7 per plan (CI needs a Docker-capable runner).
- `Secure` cookie flag off locally; env-driven in Phase 5 behind TLS.

## Phase 3: Brand Starter (complete)

**Built**
- Flyway V2: `assets`, `brand_profiles`, `brand_profile_versions`, `logo_templates` with 9 seeded SVG templates.
- Curated catalogues in code: 12 palettes and 5 font pairings, mapped per business category.
- `LogoRenderer`: deterministic token substitution (same inputs give identical SVG), XML-escaped names, font size scaled by name length.
- `SvgSanitiser`: rejects DOCTYPE/entities (XXE), strips scripts, event handlers, `javascript:` links and foreign objects.
- `BrandService`: save from template, upload own logo (PNG/JPG/WEBP/SVG, max 5MB), change look, append-only versioning, revert.
- PNG download rendered from the stored SVG with Batik at 1024px width.
- Tenant-namespaced storage keys (`businesses/{id}/...`) behind `StoragePort`; local-filesystem implementation for dev/test.
- Frontend `/brand`: create-or-upload choice, template/palette/font pickers with live preview, PNG/SVG download, version history with revert. Onboarding LOGO step links to it.

**Verification**
- `mvn verify`: 25 tests pass (18 unit incl. ArchUnit, 7 integration).
- Integration tests cover deterministic preview, save, SVG and PNG download (PNG magic bytes), look change, revert, sanitised upload, and cross-tenant 404.
- Live API check: save, SVG download, PNG download (1024x315 RGBA), look change and revert all worked.
- `next build` passes; `/brand` returns 200.

**Not verified:** the `/brand` page was not exercised in a real browser (no browser automation here). Only the HTTP shell and the API behind it were checked. Playwright coverage is planned for Phase 4.

**Decisions**
- ADR-11: Revert appends a new version (history is never rewritten), so reverting to v2 produced v5.
- ADR-12: Uploaded rasters are stored as-is and not re-encoded. EXIF stripping and dimension checks from docs/06 are still open.
- ADR-13: Brand fonts are named only; web-font loading is deferred to Phase 4 rendering. Logo SVGs reference system fallback fonts, so PNG output may use fallback faces.
- Storage is a local filesystem implementation. S3/MinIO adapter arrives with infrastructure in Phase 5.

**Bugs found and fixed during the phase**
- Sanitiser skipped the sibling after removing a node (iteration over a live NodeList).
- New brand profile pre-snapshotted before its row existed (FK violation).
- Upload-only brands failed on NOT NULL palette/font; new profiles now start from category defaults.
- Relative storage root failed its own path-traversal check.

## Phase 4: Website engine (complete)

**Built**
- Flyway V3: `templates`, `template_versions`, `websites`, `website_pages`, `page_sections`, `website_published_versions`, plus the six seeded templates (service business, salon and beauty, restaurant, retail and clothing, professional services, startup and corporate). Each template is a versioned list of sections.
- Eight reusable section types: hero, about, services/menu, gallery, hours, location, contact, WhatsApp button. Hours, location and contact read from the business profile so facts are entered once.
- `SectionContentValidator` whitelists fields per section type, caps lengths and item counts, strips control characters and checks that every picture belongs to the same business. Text is stored as plain text and escaped by React when rendered.
- Draft and publish are separate. Publishing writes an immutable snapshot; the public API reads only snapshots. Edits after publishing do not reach the live site until the next publish.
- Website addresses: generated from the business name, unique, reserved words blocked, availability check with a suggestion, change of address.
- Picture upload: type detected from file signature (PNG, JPG, WEBP), 5MB limit. Public pictures are served only if the published snapshot references them.
- Business profile update is now partial (null keeps a value, blank clears it) and accepts a new business name.
- Frontend: shared `SiteRenderer` used by both the editor preview and the live site, guided editor at `/website` (plain-language tabs, autosave after 1.2s, local backup and recovery of unsaved edits, phone/computer preview, publish confirmation), live site at `/site/{address}`.
- Platform pages moved into a `(platform)` route group so customer websites render without the Brightway header and footer.

**Verification**
- `mvn verify`: 44 tests pass (32 unit including ArchUnit and validator tests, 12 integration including the new `SiteFlowIT`).
- `SiteFlowIT` covers the draft to publish lifecycle, edits not leaking before publish, unpublish, picture ownership and public visibility, address uniqueness and reserved words, and cross-tenant 404 on every write route.
- `scripts/smoke-phase4.sh`: 15 of 15 checks pass against the running backend and frontend (create site, edit, draft hidden, publish, live page content, no platform header on customer site).
- `next build` passes.

**Not verified:** the editor page (`/website`) was not driven in a real browser. Only the route shell was checked. Autosave timing, recovery from local storage, picture upload from the browser and the publish dialog are untested end to end. Playwright coverage is needed before launch.

**Decisions**
- ADR-14: Public pages and public API read snapshots only; the draft is never exposed.
- ADR-15: The public site is a Next.js server route (`/site/{address}`) sharing one renderer with the editor preview, so preview and live match.
- ADR-16: Autosave covers section content. The "My details" and address tabs use an explicit save button.

**Known limitations carried forward**
- Customer websites are reachable at `/site/{address}`. Hostname routing for `{address}.brightwaydigital.co.za`, custom domains and SSL are Phase 5. The publish dialog already names the future address.
- Opening hours live in a JSON column that does not keep key order, so hours are sorted by weekday name for display. Unusual labels sort alphabetically after the weekdays.
- Brand fonts are named in CSS but not loaded as web fonts, so visitors see the fallback font stack.
- Publishing is not yet gated by a paid plan (Phase 6).
- Contact form enquiries, SEO settings, rollback to an earlier published version, and template upgrades are not built yet.
- The six templates differ in section mix and order only. They share one visual style, so a designer pass (risk R-2) is still needed.

**Bugs found and fixed during the phase**
- Test generics errors in the new tests (raw `Map` and wildcard types).
- Root layout wrapped customer websites in the Brightway header; fixed with route groups.

## Phase 5: Publishing (complete)

**Built**
- Flyway V4: `domains`, `domain_transactions`, `domain_renewals`, `website_analytics`, and suspension columns on `websites`.
- Host routing: `{address}.brightwaydigital.co.za` and connected custom domains (plus the `www.` variant) reach the right website through a Next.js middleware that asks the backend `GET /api/v1/public/hosts/resolve`. Customer hosts only ever render their own site, never the dashboard.
- Connect a domain the customer already owns: ownership is proved with a TXT record (`_brightway-verify.{domain}` = `brightway-verify={token}`) checked with a real DNS lookup (`DnsTxtVerifier`, JNDI). The customer gets plain-language steps with copy buttons. Unverified domains are not routed. After 7 unverified days the status becomes "couldn't connect it yet" and the customer can retry.
- Buy a domain through `RegistrarPort`. Only a **mock registrar** exists. It is labelled: startup warning, `testMode: true` in the API, and a "Test mode" banner in the UI. The customer must supply the registrant name and email and confirm the address is registered in their name, so they remain the legal registrant. A renewal row with the cost is recorded.
- Secure connections: `GET /api/v1/internal/tls-allowed?domain=` answers yes only for connected custom domains and existing platform addresses. `deploy/Caddyfile` uses it for on-demand certificates and uses a wildcard certificate for platform addresses.
- Suspension: suspended sites answer 503 `SITE_SUSPENDED` and show a holding page; publishing is blocked; reinstating restores the previous state. Admin entry points exist in `SiteService`; the admin portal arrives in Phase 6.
- Visitor numbers: page views per day and page, no visitor identifiers, bots and Do Not Track skipped. The dashboard shows numbers only when real rows exist, otherwise an empty state.
- Rate limiting now also covers public POST endpoints (60 per minute per address and path) and cleans up its own memory.
- Dashboard shows website status, address, connected domain and visitors.

**Verification**
- `mvn verify`: 55 tests pass (37 unit including ArchUnit and domain-name rules, 18 integration including the new `PublishingFlowIT`).
- `PublishingFlowIT` covers: connect, wrong and right DNS values, routing and certificate checks before and after verification, `www.` variant, duplicate and cross-tenant refusal, removal freeing the name, purchase rules (terms, name, email, taken names), platform address resolution (reserved words, nested labels), suspension and reinstatement, and analytics (bots ignored, path sanitised, cross-tenant 404).
- `scripts/smoke-phase5.sh`: 19 of 19 checks pass against the running stack using `Host:` headers (host routing, purchased domain routing, TLS check, pending verification, visit counting). `scripts/smoke-phase4.sh` still passes.
- `next build` passes.

**Not verified**
- **Real DNS verification** was not run against real domains. Tests stub the DNS lookup; the JNDI lookup itself is untested against live records.
- **`deploy/Caddyfile`** has not been run (no Caddy or Docker here). Certificates, the wildcard DNS challenge and on-demand issuing need a staging test.
- **Browser behaviour** of the domain page and the visit beacon was not tested in a real browser.

**Decisions**
- ADR-17: Suspension is separate columns, not a status, so reinstating returns the site to exactly its earlier state.
- ADR-18: Verification proves ownership only. Whether the domain's routing record (CNAME) points to us is not yet checked, so a verified domain can still show nothing until the customer adds it.
- ADR-19: The visit counter is relayed through a same-origin Next.js route so it works on any customer host without CORS.
- ADR-20: Page views only. "Visits" would need a cookie or fingerprint; we chose not to collect either.

**Known limitations carried forward**
- Mock registrar only; real domain sales need a reseller adapter and Phase 6 payment before the purchase is charged. Today no money moves.
- Custom domains are not yet limited to the Business plan (plans arrive in Phase 6).
- Domain renewals are recorded but nothing renews or reminds yet.
- `X-Forwarded-For` is trusted for rate limiting. This must be restricted to the trusted proxy before launch (Phase 7 hardening list).
- The rate limiter is in memory and per instance.

## Launch readiness: enquiries, admin portal, search basics, plan wording (in progress)
Note: the commercial work between Phase 5 and this entry (billing, PayFast, shop, HostAfrica, AI logos, consent, multi-website) is not yet logged here.

**Built**
- **Contact form and inbox.** A new `enquiries` module uses the `enquiries` table from V5.
  - Visitors send messages from the contact part of a published website. The form posts to the same-origin `/api/enquiry` relay, which forwards to `POST /api/v1/public/sites/{address}/enquiries`.
  - The form has a hidden honeypot field and checks that the contact detail is an email or phone number. It is limited to 50 messages per website per day, on top of the public per-minute rate limit. Only published, unpaused websites accept messages.
  - The owner gets an email with every visitor value HTML-escaped, a `/enquiries` inbox (statuses new, read and replied), a "Messages" nav link and a dashboard banner. Owner routes go through `TenantAccess`, so other businesses get 404.
- **Admin portal.** A new `admin` module and the `/admin` page.
  - Routes are under `/api/v1/admin`, with per-route roles:
    - Support and admins search customers and pause or reinstate a website. A reason is required and the owner is emailed.
    - Finance and admins list payments.
    - Only admins switch feature flags, read the audit log and check it.
  - `shared.audit.AuditLog` writes hash-chained rows to `audit_logs` in the same transaction as the action, under an advisory lock. `GET /api/v1/admin/audit/verify` walks the chain. The V5 trigger still blocks updates and deletes.
  - Security fix: method-level role denials returned 401 (the 403 went through an error dispatch with no login). They now return 403.
- **Search basics on every customer website.**
  - Page title (name and area), description, canonical URL, Open Graph and Twitter preview tags, and schema.org `LocalBusiness` JSON-LD built only from facts the owner entered, with `<` escaped.
  - Per-website `sitemap.xml` and `robots.txt`. The host router already sends customer hosts there. `robots.txt` blocks order confirmation pages, and paused or missing websites disallow everything.
  - The platform `robots.txt` hides account pages.
- **Plan wording.**
  - V15 lists the contact form and "Set up so Google can find you" on Starter.
  - It removes "Search engine settings (coming soon)" from Professional, because owners can't edit search settings.
  - It rewords the `seo_settings` flag, which stays off and is reserved for that feature.
  - The landing page plans match the database again. They had drifted since V10.

**Verification**
- New `EnquiryFlowIT` (2 tests) and `AdminFlowIT` (3 tests): role matrix, cross-tenant 404s, escaping in emails, honeypot, unpublished sites, suspend and reinstate reaching the public API, audit rows, chain intact, trigger refusing edits and deletes.
- `ModuleBoundaryTest` has new rules: `enquiries` may only use site, tenancy and shared, and no module may depend on `admin`. All 11 pass, and all 46 unit tests pass.
- Run together, `EnquiryFlowIT`, `AdminFlowIT`, `PublishingFlowIT` and `ShopFlowIT` pass (12 tests).
- The integration test context now lifts the sign-in rate limit. All flow tests share one context and one client address, so the extra sign-ups made later classes fail depending on run order. Production still uses 10 per minute.
- `next build`, `tsc` and `next lint` pass.

**Not verified**
- The full `mvn verify` did not complete cleanly. Another session was rebuilding `target/` during the run (`ClassNotFoundException` and "Not a managed type" for unchanged classes). Rerun it once nothing else is building.
- Nothing was tested in a real browser: the contact form, inbox and admin page were not opened.
- `sitemap.xml`, `robots.txt` and the preview tags were not fetched from a running server, and the preview tags were not checked with Google's or Facebook's tools.

**Known limitations**
- Staff can't reply to enquiries from the inbox. Owners reply by email or phone.
- There is no support request queue or customer-side help request yet (PRD H2). The tables exist from V5.
- The admin portal doesn't cover payment reconciliation, template management, plan prices or customer impersonation.
- Customer-editable search settings (custom title, description, preview picture) are not built.
