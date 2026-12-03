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
