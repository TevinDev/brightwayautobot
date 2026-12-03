# 07 — Implementation Plan & Acceptance Criteria

One phase at a time; each phase ends with a green build, all tests passing, docs updated, and the previous phase's acceptance re-verified (regression gate).

## Phase 1 — Product specification (this document set) ✅ on approval

Deliverables: docs 01–08. Acceptance: Brightway reviews and approves; OQ list answered or assigned owners; frozen scope for Phase 2.

## Phase 2 — Foundation

Tasks:
1. Repo scaffolding: Maven multi-module layout (or single module w/ packages), Spring Boot 3/Java 21, Next.js 14+ TS, ESLint/Prettier, Docker Compose (Postgres, MinIO, MailHog), Makefile/justfile.
2. CI pipeline: build, unit, integration (Testcontainers), frontend typecheck/lint, ArchUnit boundary test.
3. Flyway V1 (+users, businesses, business_members).
4. Authentication: register/verify/login/refresh/reset, BCrypt, rate limiting (in-memory), session model.
5. Tenancy: membership resolution, repository base with business scoping, cross-tenant test harness (empty suite, populated from Phase 3).
6. Business profile CRUD + hours/location/contact.
7. Frontend: app shell, design system foundation (tokens, Button, Input, Card, Stepper), registration + login + onboarding step framework with server-side state.
8. Admin skeleton: separate route group + role model (no features yet).

Acceptance:
- `docker compose up` runs full stack; register → verify email (MailHog) → login → complete onboarding steps with refresh-resume.
- Two businesses created; API attempt to read business B as user of business A → 404 (automated test).
- ArchUnit passes; CI green; lint/typecheck clean.

## Phase 3 — Brand Starter

Tasks: Flyway V2; curated palettes/fonts per category; 9–12 SVG logo templates (parameterised); logo preview + PNG/SVG rendering (Batik or svg→png via resvg-java); brand profile versioning; download endpoints; frontend brand flow (upload vs create; previews); brand starter API tests.

Acceptance:
- Same inputs always render identical logo (determinism test).
- PNG and SVG download byte-valid; SVG round-trips.
- Brand changes create a new version; revert restores prior exact state.
- Upload path stores sanitised asset in MinIO with namespaced key.

## Phase 4 — Website engine

Tasks: Flyway V3; 6 templates authored as versioned section compositions; section component library in React (shared by preview + live renderer); draft CRUD (pages, sections, reorder, visibility); autosave + draft recovery; image replacement + curated stock seeds; preview tokens; publish/unpublish → snapshot; Next.js site-renderer service with hostname routing; subdomain reservation + availability; guided editor UI with checklist; publish confirmation.

Acceptance:
- Template preview renders with brand applied on mobile 360px and desktop.
- Publish produces immutable snapshot; editing after publish does not affect live site until next publish.
- Autosave: type → force-close tab → reopen → content restored (e2e Playwright).
- All 6 templates pass visual smoke (screenshots per breakpoint).
- Subdomain conflict → suggested alternatives; reserved words blocked (tests).

## Phase 5 — Publishing

Tasks: Flyway V4; domain entity/status state machine; mock RegistrarPort; TXT verification flow + plain-English status; SSL: local simulation via wildcard + documented prod approach (OQ-2); analytics beacon + daily aggregation; holding page on suspension; domain purchase flow (mock) with customer-as-registrant data; renewals model.

Acceptance:
- Connect-custom-domain flow: verification succeeds/fails paths tested against mock; statuses correct.
- `*.brightwaydigital.co.za` (local: `*.lvh.me`) serves published sites from snapshot cache; publish invalidates (verified within 5s).
- Suspended site shows holding page; reactivation restores.
- Analytics show only real recorded visits (seeded via beacon e2e).

## Phase 6 — Commercial features

Tasks: Flyway V5/V6/V7 + seeds; plans (effective-dated, admin CRUD); subscription lifecycle incl. non-payment grace; PaymentGatewayPort + mock + manual EFT reconciliation; entitlement enforcement at publish; admin portal (customers, businesses, templates, plans/pricing, domains, payments, support queue, feature flags, metrics, suspend); audit log UI + chain hash; support module (FAQ, requests, threads, WhatsApp deep link); admin 2FA (TOTP); e-commerce-lite: catalogue sections + order capture (no payment processing unless provider contracted — OQ-4).

Acceptance:
- Plan change gates/ungates custom domain + sections correctly (tests).
- Every admin mutation appears in audit with before/after.
- Pricing change creates effective-dated plan; existing subscriptions unaffected; new signups see new price.
- Mock payment webhook drives subscription ACTIVE; failure drives PAST_DUE → grace → suspend (time-travel test).
- Support thread round-trip customer ↔ staff.

## Phase 7 — Testing & launch

Tasks: full cross-tenant + authz matrix suites; Playwright e2e for J1–J6 journeys; Lighthouse/3G performance budget on published sites; OWASP ASVS L1 review; load test (k6, 50 rps reads); backup/restore drill; runbooks (deploy, incident, breach, data subject requests); UAT with 8–10 non-technical entrepreneurs; seeded content/stock library completion; production infra provisioning (OQ-5).

Acceptance (GA gate):
- All suites green; e2e for all journeys green on CI.
- Published site Lighthouse mobile ≥ 90 perf, ≥ 95 a11y.
- UAT: 8/10 participants reach published site unaided < 30 min; blocking findings fixed.
- Pen-test criticals closed; runbooks approved; backup restore verified.

## Standing rules per phase

- No phase starts until prior phase acceptance is verified.
- Mocks labelled in code and UI ("Test mode" badge).
- Docs (architecture/ERD/API) updated with any drift in the same commit.
