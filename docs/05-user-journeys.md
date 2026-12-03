# 05 — User Journeys

## J1 — First-time customer (happy path)

1. **Landing:** "Get my business online" hero; plan prices visible; "How it works" 3 steps; WhatsApp float. No jargon.
2. **Sign-up:** one screen, 7 fields (PRD A1), SA phone help-text, category picker with icons. Button: "Start my website".
3. **Email verify:** friendly interstitial; link opens to onboarding.
4. **Onboarding steps** (each skippable-where-safe, saved server-side):
   - Step 1 "Tell us about your business": description, WhatsApp number, location.
   - Step 2 "Your logo": choice — "I have a logo" (upload) / "Create one for me".
   - Step 3 (create path): pick from ~9 logo options for the category (rendered with their name), pick palette, pick font pairing; live previews; "Save my brand".
   - Step 4 "Choose your look": 6 template cards pre-populated with their brand; tap = live preview.
5. **First sight of the site:** populated with defaults from category + their details. Confetti moment: "Your website is ready to make your own."
6. **Guided edit:** checklist card ("Make it yours: ✓ Change your text, ⬜ Change pictures, ⬜ My hours…"); each opens a focused panel, autosave tick.
7. **Preview:** full preview (mobile/desktop toggle), share draft link.
8. **Address:** "Pick your website address" — suggested subdomain from business slug + availability; or "I have my own address" (guided connect; verification explained as "we'll check it's really yours").
9. **Choose plan:** plain comparison table; recommended plan; VAT-inclusive price; "Cancel anytime".
10. **Publish:** confirm screen: "Your website will go live at thandissalon.brightwaydigital.co.za" → success screen with share buttons (WhatsApp first).

## J2 — Returning customer (edit cycle)

Dashboard → "Edit my website" → same guided editor on the draft → changes visible only after "Publish" (explicitly shown: "Changes waiting: 3 — Publish now"). Rollback available from versions list in plain terms.

## J3 — Custom domain connector (Danie)

Plan upgrade prompt if Starter → Business. Choose "Use my own address" → enter `danieconsulting.co.za` → shown exact record value with copy button ("Give this to where you bought your address") → status page: "Checking your address — usually takes a few hours" → ACTIVE: "Your website is now at danieconsulting.co.za". Failure path: plain-English troubleshooting card + "Chat to us on WhatsApp".

## J4 — Support

Any screen → Help (always in nav): FAQ search; "Chat on WhatsApp" deep link with business context; "Send us a message" → thread in dashboard. Support staff see business snapshot, plan, website status, recent actions.

## J5 — Admin (Brightway staff)

Login to admin portal (separate URL, separate role) → work queue: support requests, expiring domains, pending payments. Customer detail: identity, business, site, domain, subscription, payments, audit trail. Actions (suspend, plan override) require typed confirmation and write audit entries.

## J6 — Website visitor

Lands on published site (mobile) → hero with WhatsApp button → services/menu → tap-to-call, tap-to-WhatsApp, hours, map link → enquiry form (name, contact, message; no login) → owner sees it in dashboard + email notification.

## Journey success metrics

- Time-to-first-publish < 30 min (target p50 15 min).
- Onboarding step completion rates per step (instrumented).
- Support contacts per 100 publishes (target < 10).
- Published-site WhatsApp CTA click-through.
