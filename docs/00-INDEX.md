# Brightway Digital — Phase 1 Specification Set

Status: Draft for review — no implementation has started.

| # | Document | Purpose |
|---|----------|---------|
| 01 | [Product Requirements (PRD)](01-product-requirements.md) | Vision, personas, functional requirements per module, UX rules |
| 02 | [System Architecture](02-architecture.md) | Modular monolith, components, tenancy, publishing, infrastructure |
| 03 | [Database Design & ERD](03-database-design.md) | Entities, relationships, keys, indexes, Flyway strategy |
| 04 | [API Contracts](04-api-contracts.md) | REST endpoint catalogue, conventions, auth, error model |
| 05 | [User Journeys](05-user-journeys.md) | End-to-end customer, admin, and support flows |
| 06 | [Security Requirements](06-security.md) | Authentication, tenant isolation, POPIA, audit, rate limiting |
| 07 | [Implementation Plan](07-implementation-plan.md) | Phase-by-phase tasks and acceptance criteria |
| 08 | [Risks & Open Questions](08-risks-open-questions.md) | Missing requirements, decisions needed, risk register |

## Reading order

1 → 2 → 3 for engineering; 5 for UX; 6 before any code; 7 is the execution contract; 8 must be answered by Brightway before Phase 2 begins.
