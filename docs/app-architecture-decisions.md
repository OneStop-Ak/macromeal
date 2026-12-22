# MacroMeal app — architecture decisions

Reference record for the web application that runs the business. The working
code lives in the `macromeal-phase0` scaffold; this is the decision log.

## Stack

| Layer | Choice | Note |
|---|---|---|
| Backend | Spring Boot 3.4 / Java 21 | Virtual threads, no reactive model |
| Database | PostgreSQL 16 | Single engine; JSONB for the micronutrient map |
| Frontend | React + Vite + TypeScript, Tailwind + shadcn/ui | Static files, no Node in production |
| Mobile | PWA | Installable, offline menu cache; no native app |
| Auth | Spring Security + JWT, phone OTP | Indian consumers expect phone login |
| Payments | Razorpay, UPI presented first | UPI P2M has no MDR; cards ~2% |
| Migrations | Flyway | `ddl-auto: validate` in every environment |
| Local dev | Docker Compose | Same artifact deploys to the VPS |

## The decisions that matter

**Modular monolith, not microservices.** One app, package boundaries enforced by
ArchUnit tests so each module exposes only its `api` sub-package. At ~50 orders a
day, splitting services would turn one transaction into a distributed saga for no
benefit. The seams are cut, so extraction later is a week's work. Revisit at three
outlets or a second engineer.

**Postgres, not Mongo.** The domain is relational to its core (recipe → item →
ingredient → nutrient, resolved recursively) and orders, payments and wallet
debits need real ACID.

**Composition stored per 100 g raw weight, always.** Cooking moves water, not
nutrients. Yield factors live in their own table and are applied at calculation
time. Every recipe quantity declares RAW or COOKED; a COOKED quantity with no
yield factor throws rather than assuming 1.0. This is the single most consequential
rule in the schema — mis-stating raw vs cooked weight is a 2.5× error on rice and
the most common cause of wrong restaurant macro claims.

**Recipes nest.** A sauce is a COMPONENT recipe reused across MENU_ITEMs; fix it
once and everything above recomputes. A database trigger blocks cycles, including
transitive ones.

**Nutrition computed on write, cached, never computed on read.** The public menu
is one indexed query per dish. An `input_hash` fingerprint detects staleness; a
recursive function finds which recipes to recompute when an ingredient changes.

**Nutritionist sign-off enforced by a check constraint.** `status = 'VERIFIED'` is
rejected unless `verified_by` and `verified_at` are set. Placeholder ingredient and
RDA values are marked in the data so a half-seeded database cannot ship invented
percentages. This is the credibility gap closed in the schema rather than in a
process someone promises to follow.

**Order nutrition will be snapshotted, not referenced** (MVP 2). An order placed in
March must still show what the customer was told in March — a nutritional claim has
to be reproducible after the fact.

## Data sources — non-negotiable

- Ingredient composition → ICMR-NIN **Indian Food Composition Tables (IFCT) 2017**.
  USDA values are wrong for Indian rice, dals and dairy.
- RDA reference values → ICMR-NIN **RDA 2020**.
- The nutrition card must state which reference profile a % figure is based on.
  Under FSS (Labelling and Display) Regulations 2020 the basis is part of the claim.

## MVP sequence

| Phase | Ships | Weeks |
|---|---|---|
| 0 | Compose, schema, module boundaries, nutrition engine | 2 |
| 1 | IFCT ingredient DB, admin recipe builder, public menu, QR cards | 4 |
| 2 | Cart, FLEX bowl builder with live macros, phone OTP, Razorpay, kitchen display | 4 |
| 3 | Accounts, macro goal calculator, subscriptions, prepaid wallet ledger | 4 |
| 4 | Inventory from recipe consumption, live COGS, prep lists, sales dashboard | 4 |
| 5 | Multi-outlet, ONDC, loyalty, referrals | Month 6+ |

MVP 1 ships the engine and menu *before* ordering exists — the restaurant gets
working QR nutrition cards and the nutritionist gets a verification tool, with no
ordering complexity.

## Deliberately left out

Kafka (cron-shaped work, not stream-shaped), Kubernetes (one VPS), Redis (until
Phase 2, for OTP TTL), Keycloak (~1 GB RAM for unused features), Elasticsearch,
recommendation ML, native mobile app, delivery rider tracking (Swiggy and Zomato
already do it), admin CMS.

## Running cost

Roughly ₹2,500–3,000/month for a single outlet: 4 GB VPS in Mumbai or Bangalore,
domain, SMS OTP, nightly `pg_dump` to Cloudflare R2 (zero egress, unlike S3), plus
Razorpay's per-transaction cut. Verify at the time — these move fastest.

## Open risk

The MVP 3 macro goal calculator produces personalised intake targets, which edges
from food labelling toward dietary advice. Mitigation: output ranges not
prescriptions, visible disclaimer, and the consulting nutritionist signing off on
the formula and its bounds. Settle before building, not after.
