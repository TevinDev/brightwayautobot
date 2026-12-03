# 02 — System Architecture

## 1. Style

Modular monolith: one Spring Boot 3 (Java 21, Maven) deployable for the platform API; one Next.js (TypeScript) app for the customer application; one separate lightweight route for serving published websites (see §5). No microservices.

Modules (Maven packages/enforced boundaries, single database):

```
brightway-platform (single Spring Boot app)
├── identity        — users, auth, sessions, roles
├── tenancy         — businesses, membership, ownership resolution
├── onboarding      — guided registration state machine
├── branding        — brand profiles, logo templates, palette/font catalogue
├── templates       — template registry + versioning
├── site            — websites, pages, sections, draft/publish, rendering data
├── publishing      — subdomains, domain mgmt, registrar adapter, status
├── assets          — uploads, S3-compatible storage, image processing
├── billing        — plans, subscriptions, payment gateway adapter
├── support         — help, FAQ, support requests
├── analytics       — visit collection, aggregation
├── admin           — admin portal API, feature flags, metrics
└── shared          — audit, errors, rate limiting, security plumbing
```

Rule: modules communicate through interfaces in the same process; no module reads another module's tables directly. Enforced by ArchUnit test.

## 2. Runtime topology

```
                    ┌──────────────────────────────┐
  Internet ───────► │  CDN / reverse proxy (TLS)    │
                    └──────┬───────────────┬────────┘
                           │               │
             app.brightwaydigital.co.za   *.brightwaydigital.co.za
                    (dashboard+API)        (published customer sites)
                           │               │
                ┌──────────▼─────┐   ┌──────▼─────────┐
                │ Next.js app    │   │ Site renderer    │
                │ (customer UX)  │   │ (see §5)         │
                └──────────┬─────┘   └──────┬──────────┘
                           │                │
                ┌──────────▼────────────────▼──────┐
                │  Spring Boot platform API          │
                │  (REST, JWT sessions, RBAC, audit) │
                └──────┬───────────┬──────────┬────┘
                       │           │          │
                  PostgreSQL   S3-compatible  Payment adapter
                  (Flyway)     object store   (mock in dev)
                       │           │
                       │      image processing
                  Redis (sessions, rate limits — optional Phase 2, in-memory fallback)
```

## 3. Request flows

### 3.1 Dashboard/API
Browser → Next.js (SSR pages + `/api` proxy or direct fetch) → Spring REST with JWT access token (short-lived) + refresh token (httpOnly cookie). Tenant context resolved server-side from the authenticated user's membership; never from a client-supplied tenant ID.

### 3.2 Published site
Request for `thandissalon.brightwaydigital.co.za` → edge resolves hostname → site renderer fetches the published snapshot (cached, invalidation on publish) → server-renders HTML with the business's brand tokens, sections, and SEO tags → CDN caches. Read path never touches the editor database state; only immutable published snapshots (see §4).

### 3.3 Publishing
Editor "Publish" → platform validates plan entitlement → atomically versions the draft into `website_published` snapshot → publish event → renderer cache invalidation.

## 4. Data/versioning model

- Draft state: current `website_pages`/`page_sections` rows, freely editable, autosaved.
- Published state: an immutable JSON snapshot per (website, version) stored in the `websites`/publish tables; the renderer reads only snapshots. This guarantees published-site stability during editing and cheap rollback (re-point to previous version).

## 5. Published-site rendering options (decision D-1, see risks)

Recommended: **Next.js site-renderer service** (separate app) that consumes published snapshots via a platform-internal read API and serves per-hostname sites. Rationale: same React/TS component library renders template sections identically in editor preview and live site; SEO-friendly SSR; cache-friendly.

Rejected: rendering inside the Spring app (no React component reuse, weaker preview parity).

## 6. Integrations (all behind adapter interfaces)

| Integration | Interface | MVP impl |
|---|---|---|
| Domain registrar | `RegistrarPort` (check, purchase, verify, renew, status) | `MockRegistrar` (dev/test, explicitly labelled) |
| Payments | `PaymentGatewayPort` (initiate, verify, webhook) | `MockGateway` + manual reconciliation |
| Object storage | `StoragePort` | MinIO (local), S3-compatible in prod |
| Email/notifications | `NotificationPort` | SMTP/console mock |
| SMS/OTP (later) | `OtpPort` | none in MVP |

## 7. Tenancy model

Shared schema, shared rows: every tenant-owned row carries `business_id` (UUID) FK to `businesses`. Enforced at three layers:
1. **JPA level:** every tenant repository extends a base that injects the current business from the security context (Hibernate `@Filter` or Spring Data specification).
2. **Service level:** ownership resolution service; every use-case takes `BusinessId` from authenticated context, verified against `business_members`.
3. **Test level:** automated cross-tenant suite attempts IDOR on every endpoint.

No `business_id` is ever accepted from the request body for authorization purposes.

## 8. Environments & infrastructure

- Local: Docker Compose (Postgres, MinIO, platform, site-renderer, Next.js, MailHog). No cloud dependency required to run locally.
- CI: build + unit + integration (Testcontainers Postgres) + cross-tenant security suite + frontend lint/typecheck/e2e (Playwright).
- Deployment (target, when infra is chosen): containerized to a single region (SA or POPIA-adequate, OQ-5), managed Postgres, managed S3-compatible storage, CDN in front.
- Secrets via environment variables/secret manager; never in code or compose files committed to the repo (`.env.example` documents keys).

## 9. Observability

Structured JSON logs with correlation ID, Actuator health/metrics, admin metrics page reading the same data. Error tracking hook (Sentry-compatible) optional; OQ-6.

## 10. Key architectural decisions (ADR summary)

| ID | Decision |
|---|---|
| ADR-1 | Modular monolith, shared DB, package boundaries enforced by ArchUnit |
| ADR-2 | Published sites served from immutable snapshots, not live editor data |
| ADR-3 | Next.js renderer for published sites (single React component library for preview + live) |
| ADR-4 | Registrar, payment, storage, email behind ports; mock impls only in dev/test |
| ADR-5 | UUIDs as PKs; human-readable slugs only for public URLs |
| ADR-6 | Draft/publish separation; published version rollback = re-pointer |
