# Brightway Digital — Website Platform

Multi-tenant SaaS that takes South African small businesses from "I have a business idea"
to a live, professional website. See `docs/` for the full specification.

## Repository layout

| Path | What it is |
|---|---|
| `docs/` | Phase 1 specification set (PRD, architecture, ERD, API, security, plan) |
| `backend/` | Spring Boot 3 / Java 21 modular monolith (`brightway-platform`) |
| `frontend/` | Next.js 14 customer application |
| `scripts/devdb.sh` | Local Postgres cluster helper (no Docker needed) |
| `docker-compose.yml` | Full local stack for Docker machines |

## Local development (this machine)

Docker is unavailable, so the dev database is a user-owned Postgres 18 cluster on port 5433:

```bash
scripts/devdb.sh start        # first run: initdb + create databases
# backend
cd backend && mvn spring-boot:run      # needs JDK 21 (see below)
# frontend
cd frontend && npm run build && npm start
```

App: http://localhost:3000 — API: http://localhost:8080 (Swagger at /swagger-ui.html)

JDK 21 lives in `~/tools/jdk-21*` (not installable via sudo on this box):
`export JAVA_HOME=$(ls -d ~/tools/jdk-21*) && export PATH=$JAVA_HOME/bin:$PATH`

## Tests

```bash
cd backend && mvn verify       # unit + ArchUnit + integration (needs devdb running)
cd frontend && npm run build   # lint + typecheck + build
```

Integration tests run against `brightway_it` on the local cluster.

## Status

- **Phase 1 (Specification): complete** — `docs/`
- **Phase 2 (Foundation): complete** — auth, tenancy isolation, onboarding, business profiles
- **Phase 3 (Brand Starter): complete** - logo templates, palettes, fonts, PNG/SVG download, versioning
- **Phase 4 (Website engine): complete** - six templates, guided editor with autosave, publish snapshots, live site at `/site/{address}`
- **Phase 5 (Publishing): complete** - host routing, custom domains with DNS ownership check, mock registrar (test mode), TLS gate and Caddy config (untested), suspension, visitor numbers
- Phase 6 (Commercial): plans, PayFast, online shop, domain reselling and consent are built (not yet logged in `docs/09`)
- Launch readiness (in progress): contact form and inbox (`/enquiries`), admin portal (`/admin`, audit log), search basics (preview tags, `sitemap.xml`, `robots.txt`, structured data). See the last entry in `docs/09-implementation-log.md`.

Smoke test against a running stack: `scripts/smoke-phase4.sh` (backend started with `REQUIRE_EMAIL_VERIFICATION=false`).
