# 01 — Product Requirements Document

## 1. Product summary

**Product name:** Brightway Digital Website Platform (working name: "Brightway Sites")
**Owner:** Brightway Digital
**Market:** South African small businesses and entrepreneurs
**One-line vision:** An ordinary person with no technical or design skill can go from "I have a business idea" to a live, professional website in a single sitting, for a transparent monthly price.

## 2. Guiding principles (non-negotiable)

1. **Capitec-style experience:** extremely simple, affordable, transparent, mobile-first, human help on demand.
2. **Plain language.** Customer-facing vocabulary is restricted (see §7). No DNS, SSL, hosting, deployment, CDN, tenant, cache, slug.
3. **Never a blank page.** Every screen starts pre-filled with sensible, industry-appropriate defaults. Content generated from business category and name.
4. **Progressive disclosure.** Long forms are broken into steps; progress is saved; the user can leave and return.
5. **Nothing fake.** Mock integrations (registrar, payments) must be explicitly labelled as such in dev/test only. No feature may appear complete when it is a stub.

## 3. Personas

| Persona | Context | Key need |
|---|---|---|
| Thandi, salon owner | WhatsApp-first, entry-level Android | Get booked via WhatsApp; never see jargon |
| Sipho, plumber | No brand, no logo, works from bakkie | Look trustworthy; show services, hours, area |
| Lerato, restaurant owner | Menu changes often | Update menu herself in under 2 minutes |
| Aisha, clothing brand founder | Has Instagram, no website | Catalogue-style site linking to Instagram/checkout |
| Danie, consultant | Has a domain already | Connect existing domain with guidance |
| Brightway staff (admin/support) | Internal | Assist customers, view state, suspend/reinstate |

## 4. Functional requirements by module

Requirements are numbered `MOD-REQ-n` for traceability into the implementation plan.

### A. Registration & onboarding

- A1: Registration collects name, email, phone, password, business name, business category, WhatsApp number. Phone validated as SA number (E.164, `+27...`).
- A2: Email verification before first login. Password reset via email.
- A3: Onboarding is a step-by-step flow with a progress indicator; partial progress is saved server-side and restored on return.
- A4: Category selection from a curated list (salon, beauty, plumbing, electrical, construction, restaurant, food, clothing, retail, consulting, professional, startup, freelancer, other).
- A5: A user may own or belong to multiple businesses (business_members), but onboarding creates exactly one.

### B. Brand Starter

- B1: Two paths: "I already have a logo" (upload) and "Create one for me".
- B2: Logo creation uses editable vector templates parameterised by business name, category, and chosen palette. No random generation; every output is deterministic given the same inputs.
- B3: Colour palettes are curated per category (3–5 options). Typography pairings are curated per category.
- B4: Brand preview shows logo on light/dark, on a business card mock, and on a sample website header.
- B5: Download PNG (1024px) and SVG. PNG rendering done server-side from the SVG source.
- B6: Brand profile (palette, fonts, logo asset) is saved to the business and versioned; edits are reversible.
- B7: The design engine is a module with a template schema; AI-assisted generation may be added later without changing the public interface.

### C. Website templates

- C1: Six initial templates: Service business, Salon & beauty, Restaurant, Retail & clothing, Professional services, Startup & corporate.
- C2: Templates are composed of reusable, typed sections (hero, services/menu, gallery, about, testimonials, contact, hours, location/map, WhatsApp CTA, custom text).
- C3: Each template declares a category affinity and default section composition, default palette, and placeholder content generated from the business profile.
- C4: Templates are versioned; a published website is pinned to a template version. Template upgrades are opt-in, never automatic.
- C5: Live preview of any template populated with the customer's brand and content before selection.

### D. Guided website editor

- D1: No drag-and-drop in MVP. Editing is via guided actions with plain labels: "Change my text", "Change pictures", "Change my colours", "My contact details", "Add a service", "My hours", "Where am I located".
- D2: Sections can be shown/hidden, reordered within a limited set (up/down), and added from the template's allowed section types.
- D3: Autosave every change within 5 seconds of edit; drafts are recoverable; "unsaved changes" can never be lost by navigation.
- D4: Preview renders the draft; publish is an explicit, confirmed action showing what changed in plain English.
- D5: Image replacement from upload or curated stock library per category. Uploads are validated (type, size ≤ 5MB, dimensions) and stored in S3-compatible storage.
- D6: WhatsApp contact button configurable (number, prefilled message).

### E. Publishing

- E1: Every business gets a subdomain: `businessname.brightwaydigital.co.za` (slug rules: lowercase, alphanumeric, single hyphens, uniqueness enforced; conflicts offered alternatives).
- E2: Draft and published versions are separate. Publishing snapshots the draft; the live site always serves the published snapshot. Unpublish and republish supported.
- E3: Custom domains: customer either purchases via Brightway (registrar adapter; customer is the legal registrant) or connects a domain they own (verification via DNS TXT record; status shown as "Checking your domain" not "DNS").
- E4: SSL provisioning is automatic and invisible; failures surface as "We're setting up your secure connection, this can take up to 24 hours".
- E5: Website status states (customer language): Not started / Draft / Published / Suspended.
- E6: Registrar integration is an adapter interface; a mock implementation is used in dev/test and explicitly identified.

### F. Customer dashboard

- F1: Cards: My website (status, subdomain/custom domain, Edit, View), My brand, My plan (subscription, price, upgrade), My messages (enquiries), Visitors (only when real data exists; otherwise a helpful empty state), Help.
- F2: Enquiries (from website contact forms) are listed with status, reply via the customer's own email.
- F3: Analytics: page views, visits, top pages, referrers — only from real collected data; no fabricated numbers.

### G. Subscriptions & billing

- G1: Plans: Starter R99, Business R199, Professional R299, E-commerce R499 (proposed, admin-configurable). Plan features gate: custom domain, WhatsApp button, extra sections, SEO settings, analytics, catalogue/cart/checkout, order management.
- G2: Payment gateway abstraction (adapter interface). MVP includes a mock adapter plus manual/EFT-style reconciliation fields. No card details are ever stored by Brightway.
- G3: Trial/initial state policy: customers may build and preview before paying; publishing requires an active plan (exact trial policy: see open questions OQ-3).
- G4: Subscriptions bill monthly; proration not required for MVP; cancellation takes effect at period end; suspension policy defined in security doc §8.

### H. WhatsApp & human support

- H1: Help centre: guided help (task-based), FAQ, WhatsApp deep-link with prefilled context (business ID), support request submission.
- H2: Support request history for the customer; internal queue for Brightway staff.
- H3: Support staff can see the customer's website state and recent actions to diagnose without asking the customer technical questions.

### I. Admin portal

- I1: Separate role: `ADMIN`, `SUPPORT`, `FINANCE` (RBAC). Separate admin UI.
- I2: Capabilities: customers & businesses (view, search, suspend/reactivate), template management (CRUD, versioning, publishing), subscription plans & pricing (CRUD, effective-dated), domains (status, renewals), payments (view, reconcile), support requests (queue, assign, resolve), feature flags, platform metrics.
- I3: All admin mutations are audit-logged (who, what, when, before/after).

## 5. Non-functional requirements

| ID | Requirement | Target |
|---|---|---|
| N1 | Mobile-first responsive | All customer-facing pages usable on 360px viewport |
| N2 | Accessibility | WCAG 2.1 AA for customer-facing and published sites |
| N3 | Published page load | TTI < 3s on 3G-FAST profile for published sites |
| N4 | Availability (published sites) | 99.9% excluding maintenance |
| N5 | Data residency | Primary data hosted in South Africa or POPIA-adequate region (see OQ-5) |
| N6 | Concurrency | 500 concurrent dashboard users, 50 req/s published-site reads at launch scale |
| N7 | Backups | Daily automated backups, 30-day retention, restore tested quarterly |

## 6. Out of scope for MVP

E-commerce checkout with real payment processing (catalogue + order capture only unless a payment provider is contracted), email marketing, multi-language beyond English, app integrations marketplace, AI logo generation, drag-and-drop editor.

## 7. Customer-facing language rules

| Say | Not |
|---|---|
| Website address | Domain, URL, subdomain |
| Connect your own address | DNS, CNAME, nameservers |
| Secure connection | SSL, TLS, certificate |
| Published / Draft | Deployed, built, released |
| Change pictures | Upload assets to media library |
| Visitor numbers | Analytics dashboard |

## 8. Acceptance criteria (product level)

1. A non-technical user can complete registration → logo → template → first publish in under 30 minutes unaided (validated in UAT, Phase 7).
2. Abandoning onboarding mid-way and returning restores exact progress.
3. A published site renders correctly on Chrome Android, Safari iOS, and desktop Chrome/Firefox at common breakpoints.
4. Two different businesses' data are never visible to each other (verified by an automated cross-tenant test suite).
5. No customer-facing string contains the banned vocabulary list (automated i18n check).
