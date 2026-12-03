# 04 — REST API Contracts

Base URL (local): `http://localhost:8080/api/v1`. OpenAPI 3 spec generated at build time via `springdoc-openapi` (Maven goal `verify` fails if spec drifts). JSON only. All timestamps ISO-8601 UTC. Error envelope:

```json
{ "code": "VALIDATION_ERROR", "message": "Enter a valid South African cellphone number", "fieldErrors": [{"field":"phone","message":"..."}] }
```

## 1. Conventions

- Auth: `Authorization: Bearer <access-token>` (15 min) + refresh cookie (7 days, httpOnly, SameSite=Strict).
- Tenant scoping: business context derived from membership; endpoints that accept a business take `/businesses/{businessId}/...` where `{businessId}` is validated against the caller's memberships — 404 (not 403) on mismatch to avoid tenant enumeration.
- Pagination: `?page=0&size=20`; response `{ items, page, total }`.
- Idempotency: all POSTs that create or charge accept `Idempotency-Key` header.
- Rate limits: auth endpoints 10/min/IP; public form endpoints 5/min/IP+business.

## 2. Endpoints by module

### Identity & Onboarding
| Method | Path | Notes |
|---|---|---|
| POST | /auth/register | name, email, phone, password, businessName, category, whatsapp. Sends verification email. |
| POST | /auth/verify-email | token |
| POST | /auth/login | returns tokens |
| POST | /auth/refresh, /auth/logout | |
| POST | /auth/forgot-password, /auth/reset-password | |
| GET | /me | current user + memberships |
| GET/PUT | /me/profile | |
| GET | /onboarding/state | resumed step, saved partials |
| PUT | /onboarding/step/{step} | persist step data; server validates per-step |

### Businesses
| GET/PUT | /businesses/{id} | profile, hours, location, contact |
| POST | /businesses/{id}/logo | upload existing logo |
| GET | /businesses/{id}/members, POST invite, DELETE member | Phase 2+ (invite = email token) |

### Brand Starter
| GET | /brand-starter/palettes?category= | curated palettes |
| GET | /brand-starter/fonts?category= | curated pairings |
| GET | /logo-templates?category= | active templates w/ rendered SVG preview URL |
| POST | /brand-starter/logo-preview | templateCode, palette, businessName → SVG |
| PUT | /businesses/{id}/brand | save palette/fonts/logo (creates brand profile version) |
| GET | /businesses/{id}/brand | current brand |
| GET | /brand-starter/downloads/{logoAssetId}?format=svg\|png | signed download |

### Templates & Site
| GET | /templates | 6 templates + preview info |
| POST | /businesses/{id}/website | select template (creates website from template version) |
| GET | /businesses/{id}/website | draft state (pages, sections, content) |
| PUT | /businesses/{id}/website/pages/{pageId} | page-level (title, SEO) |
| PUT | /businesses/{id}/website/sections/{sectionId} | section content (jsonb validated per section type) |
| POST / DELETE | .../sections, PUT .../sections/{id}/order | add/remove/reorder |
| POST | .../assets | upload image (multipart; validated) |
| GET | /assets/stock?category=&q= | curated stock library |
| GET | .../website/preview-token | short-lived token for renderer preview of draft |
| POST | .../website/publish | validates entitlements; snapshot draft → published version |
| POST | .../website/unpublish |
| GET | .../website/versions, POST .../website/rollback/{version} | |

### Domains & publishing
| GET | /domains/available?name= | subdomain availability |
| PUT | /businesses/{id}/website/address | set subdomain |
| POST | /businesses/{id}/domains | connect custom (returns TXT verification) or purchase (registrar port) |
| GET | /businesses/{id}/domains/{domainId} | status in customer language + raw state |
| POST | /businesses/{id}/domains/{domainId}/verify | trigger verification check |

### Subscriptions & billing
| GET | /plans | public plan catalogue |
| GET | /businesses/{id}/subscription | current |
| POST | /businesses/{id}/subscription/change | plan code; payment intent via gateway port |
| POST | /payments/webhook | provider-signed (mock in dev) |
| GET | /businesses/{id}/payments | history |

### Support
| GET | /help/faq | public |
| POST | /support/requests | subject, message, optional business context |
| GET | /businesses/{id}/support/requests | customer history |

### Dashboard & analytics
| GET | /businesses/{id}/dashboard | composed card data |
| GET | /businesses/{id}/analytics?from&to | visits, views, top paths (real data only) |
| GET | /businesses/{id}/enquiries, PUT .../enquiries/{id} | contact-form messages |

### Admin (prefix /admin, role-checked)
| GET | /admin/customers, /admin/businesses/{id} | search & detail |
| PUT | /admin/businesses/{id}/status | suspend/reactivate (audited) |
| CRUD | /admin/templates, /admin/logo-templates | incl. versioning |
| CRUD | /admin/plans | effective-dated pricing |
| GET | /admin/payments, PUT /admin/payments/{id}/reconcile | |
| GET/PUT | /admin/domains/{id} | status ops, renewals |
| GET/PUT | /admin/support/requests | queue, assign, resolve |
| GET/PUT | /admin/features | feature flags |
| GET | /admin/metrics | counts, MRR, active sites |

### Public (unauthenticated)
| GET | /public/sites/{subdomain} | published snapshot for renderer |
| POST | /public/sites/{subdomain}/enquiry | contact form (rate-limited) |
| POST | /public/sites/{subdomain}/visit | analytics beacon (1x1 or fetch; no cookies) |

## 3. Versioning & compatibility

`/v1` prefix; breaking changes → `/v2` alongside. Published-site renderer and mobile web are the only long-lived API consumers; keep `/public/*` contract stable.

## 4. Validation rules (summary)

- Password ≥ 10 chars, checked against top-1000 common list.
- Phone: South African MSISDN (07/01…, or +27) normalised to +27.
- Subdomain slug: `^[a-z0-9](-?[a-z0-9]){1,30}[a-z0-9]$`, reserved-list blocked (www, api, app, admin, mail, support…).
- Section content validated per `section_type` schema (JSON Schema per type, server-side).
- Uploads: png/jpeg/webp/svg (SVG sanitised), ≤ 5MB.
