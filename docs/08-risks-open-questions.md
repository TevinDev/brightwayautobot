# 08 — Missing Requirements, Risks & Open Questions

## A. Open questions for Brightway (blocking or scoping)

| ID | Question | Impact if unanswered |
|---|---|---|
| OQ-1 | Company/entity + legal terms (T&Cs, privacy policy, POPIA consent text) — drafted by whom? | Blocks registration flow legally (can launch with placeholder consent mechanics, not legal text) |
| OQ-2 | Production infrastructure: which host/region, and who manages the `*.brightwaydigital.co.za` wildcard SSL + DNS? Local dev can proceed regardless. | Blocks Phase 5 production path only |
| OQ-3 | Trial policy: can customers build & preview free, and how long before a plan is required? (Proposal: build & preview free indefinitely; publishing requires a plan, 14-day money-back.) | Phase 6 gating |
| OQ-4 | E-commerce MVP: is catalogue + order capture without real online payment acceptable (orders confirmed via WhatsApp/EFT), or is a payment provider (PayFast/Paystack/Yoco) already contracted? | Phase 6 scope |
| OQ-5 | Data residency: SA hosting required/preferred? S3/DB provider choice must match. | NFR-5; affects infra bid |
| OQ-6 | Registrar partner (e.g..za reseller) — which? Adapter is provider-agnostic, but purchase flow, pricing, and margin depend on it. | Phase 5 domain purchasing |
| OQ-7 | Ops: error tracking (Sentry?) and on-call expectations; secret manager choice. | Observability depth |
| OQ-8 | Do we need VAT on displayed prices and VAT invoices? SA VAT 15% — affects billing display and invoice records. | Phase 6 |
| OQ-9 | Multi-user businesses (staff editing) needed at launch or later? Schema supports it; UI/invite flow is Phase 2+ scope. | Scope guard |
| OQ-10 | Stock imagery: licensed library (Unsplash/subscription) or commissioned SA imagery? Licences must permit commercial customer-site use. | Phase 4 content |
| OQ-11 | Support hours + WhatsApp business number that will receive the deep links. | Phase 6 |
| OQ-12 | Brand: does "Brightway Digital" have its own brand system (logo, colours, fonts) the product should match? | Frontend design tokens |

## B. Risks

| ID | Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|---|
| R-1 | Scope creep (e-commerce, drag-and-drop, AI) derails MVP | High | High | Phase gates + frozen scope per phase; new requests → backlog with phase tag |
| R-2 | Template quality insufficient to feel "professional" without designers | Medium | High | Commission designer review of the 6 templates before Phase 4 ends; budget for it |
| R-3 | Logo templates look generic → weak brand trust | Medium | Medium | Curated, category-specific, typography-led designs; designer review |
| R-4 | Domain verification UX (DNS TXT) confuses non-technical users | High | Medium | Wizard with copy-paste, "where you bought your address" guidance, staff-assisted option via WhatsApp |
| R-5 | Subdomain wildcard + SSL + CDN misconfiguration | Medium | High | Phase 5 dedicated verification; staging dry-run; holding page fallback |
| R-6 | Application-layer tenant leak (missed filter) | Medium | Critical | ArchUnit rule, mandatory cross-tenant suite in CI, deny-by-default repos; revisit Postgres RLS |
| R-7 | Payment plan enforcement disputes | Medium | Medium | Entitlement checks server-side; grace period; clear plan-change UX |
| R-8 | Non-payment → accidental data loss (POPIA exposure) | Low | High | 90-day retention + 4 warning emails before deletion; deletion blocked if disputed |
| R-9 | Single region outage takes all customer sites down | Low | High | Daily backups, restore drill, documented RTO/RPO targets (4h/24h) |
| R-10 | Search visibility (SEO) of subdomain sites poor | Medium | Medium | Per-site sitemap, metadata, structured data in Phase 4; custom-domain push in marketing |
| R-11 | Load underestimated if growth via resellers | Low | Medium | Snapshot-cache read path scales horizontally; k6 baseline in Phase 7 |
| R-12 | POPIA non-compliance (consent, residency, breach) | Medium | High | §6 security doc; runbook before GA; legal review of OQ-1/OQ-5 |

## C. Explicitly missing from the brief (my additions, need sign-off)

1. Email/SMS notification scope (verification, reset, publish, payment, suspension) — assumed email-only in MVP (SMTP).
2. Enquiry/contact-form handling and notifications — assumed in MVP (dashboard + email).
3. Draft share links (preview without login) — assumed in MVP (token, 24h).
4. Backup/restore and incident runbooks — assumed Brightway responsibility, platform must supply tooling.
5. VAT treatment (OQ-8).
6. Multi-language: English only at MVP; isiZulu/other later (affects content model — designed for it now).

## D. Recommended immediate next steps

1. Brightway answers OQ-1, OQ-3, OQ-4, OQ-5 (blocking Phase 2/6 design).
2. Approve this spec set → begin Phase 2 (Foundation) in this repo.
3. Commission designer review budget for templates (R-2, R-3).
