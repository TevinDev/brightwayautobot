# 06 — Security Requirements & Multi-Tenancy Isolation

## 1. Authentication & session management

- BCrypt (cost 12) password hashing; ≥10-char minimum, breached-password list check.
- JWT access tokens (15 min, HS256 with rotating key or RS256 — decision OQ-7), refresh tokens in httpOnly, Secure, SameSite=Strict cookies with server-side rotation and reuse-detection (refresh theft → revoke family).
- Email verification before login; password reset tokens single-use, 30-min TTL, hashed at rest.
- Login rate limiting: 5 attempts/15 min per account+IP; progressive lockout with time-unlock (no permanent lock without user action).
- Admin accounts: separate credential store flag, mandatory second factor (TOTP) — Phase 6 requirement, flagged in plan.

## 2. Authorisation & RBAC

Roles: `CUSTOMER` (site-level roles via business_members: OWNER, EDITOR, VIEWER), `SUPPORT`, `FINANCE`, `ADMIN`.
- Spring Security method security (`@PreAuthorize`) on every use-case; deny-by-default at the filter level for `/businesses/**`, `/admin/**`.
- Ownership rule: the `businessId` path variable is resolved from the authenticated principal's memberships (DB check per request, cached briefly). A caller without membership gets 404.
- Admin portal reachable only via separate hostname/path and role; customer tokens carry no admin capability ever.
- Feature/plan entitlement checks run server-side on publish and on gating endpoints (never trust the UI).

## 3. Tenant isolation (defence in depth)

1. Service layer: every tenant use-case receives `BusinessId` from security context only.
2. Repository layer: Hibernate filter / repository base class automatically appends `business_id` predicate; ArchUnit rule bans direct EntityManager/native tenant queries without the filter.
3. Tests: `CrossTenantSecurityTest` iterates every secured endpoint with a second tenant's identifiers and expects 404/401; runs in CI, non-negotiable gate.
4. Object storage keys are namespaced `businesses/{businessId}/...`; signed URLs (15 min) generated only after ownership check; listing scoped by prefix.
5. No tenant identifiers accepted from request bodies for authorisation purposes.
6. Postgres RLS as extra layer: deferred (R-6) — document revisit trigger: first external API or third-party reporting access.

## 4. Input validation & injection

- Bean Validation on all DTOs; JSON bodies strictly typed (no raw maps).
- Section content validated against per-type JSON Schema.
- Parameterised queries only (JPA); no dynamic SQL string building.
- SVG uploads sanitised (strip scripts, external refs) via allowlisted XML parser before storage; never rendered unsanitised.
- Upload constraints: type allowlist, size, dimension, magic-byte verification, EXIF strip (POPIA + footprint).
- CSP on published sites and app: `default-src 'self'`, no inline scripts (Next.js nonce or hashes), image-src includes asset CDN.

## 5. Rate limiting & abuse

- Spring `RequestRateLimiter` filter backed by Redis (fallback: in-process bucket). Per-IP and per-account buckets per endpoint class (auth 10/min, public forms 5/min, API 120/min, asset upload 10/hr).
- Enquiry endpoints: honeypot field + time-trap + per-site throttle; spam result discarded silently.
- Subdomain/username enumeration throttled and reserved-word blocked.

## 6. POPIA-conscious data handling

- Collect minimum: no ID numbers, no physical address required (optional "area served"), no date of birth.
- Consent record at registration (purpose, retention) stored with timestamp and version of terms.
- Visitor analytics: aggregate counts only, no personal identifiers, no third-party trackers on customer sites (also keeps published sites fast and trustworthy).
- Enquiry data: visitor-supplied, retained 12 months, purge job (Flyway-migrated scheduled job).
- Data subject requests: export (admin-assisted JSON bundle) and deletion (anonymise user; 30-day grace for business, then cascade hard delete) — SLA 7 days, handled via support.
- Hosting in South Africa or POPIA-adequate jurisdiction (OQ-5); cross-border transfer assessment required if any non-SA processor (e.g. overseas S3) is used.
- Breach procedure: document runbook before launch (Phase 7); notify Information Regulator as required.

## 7. Secrets & configuration

- Secrets only via environment/secret manager; `.env.example` committed, `.env` git-ignored; CI checks for committed secret patterns (gitleaks).
- Separate DB credentials per environment; least-privilege DB user (no DDL in prod after Flyway service user separation — OQ-7 covers).

## 8. Account/subscription suspension

- Suspend (admin, reason required, audited) → published site serves a neutral holding page ("This website is temporarily unavailable"), draft preserved, customer notified via email + dashboard banner.
- Reactivate restores instantly.
- Non-payment: grace 7 days (site stays live), then suspend; data retained 90 days, then deletion warning, then cascade delete (email warnings at 7/30/60/85 days).

## 9. Audit logging

- Append-only table + no UPDATE/DELETE grants.
- Logged actions: all admin mutations, publish/unpublish, domain connect/purchase, plan change, payment reconciliation, login failures bursts, permission changes, suspension.
- Log integrity: chain hash (previous_hash column) — cheap tamper evidence, Phase 6.

## 10. Testing obligations (security)

- Automated: cross-tenant suite, authz matrix test (role × endpoint), upload fuzz (bad mime, oversized, polyglot SVG), dependency CVE scan (OWASP dependency-check), secret scan.
- Phase 7 manual: OWASP ASVS L1 checklist, external pen-test before GA (contracted separately).

## 11. Web security headers checklist

HSTS (1 year, includeSubDomains — careful with *.brightwaydigital.co.za wildcard), X-Content-Type-Options, Referrer-Policy strict-origin-when-cross-origin, frame-ancestors 'self' (published sites allow none), Permissions-Policy minimal.
