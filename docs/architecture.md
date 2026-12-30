# Architecture decisions

Short records of what was chosen, what was rejected, and what would change the
decision. Written for whoever picks this up in six months, including you.

---

## ADR-001 — Modular monolith, not microservices

**Decision.** One Spring Boot application. Modules are packages with enforced
boundaries (`ModuleBoundaryTest`), each exposing only its `api` sub-package.

**Why.** A single outlet does roughly 50 orders a day. Order, payment,
inventory deduction and subscription debit all want to be one transaction — a
service split would turn an `@Transactional` block into a distributed saga for a
workload one Postgres instance handles without noticing. The failure mode is not
"the monolith won't scale", it is "evenings spent on service mesh config instead
of the macro calculator".

**Cost accepted.** One deploy unit; a bug can take the whole app down. At this
scale and with one engineer, acceptable.

**What would change it.** Three or more outlets with genuinely different load
shapes, or a second engineer who needs to deploy independently. The seams are
already cut — extraction is a week, not a rewrite.

**Rejected:** Spring Modulith. Better module semantics than hand-rolled ArchUnit
rules, but another dependency and another set of conventions. Adopt it if module
discipline starts slipping; ArchUnit is enough while one person writes all of it.

---

## ADR-002 — PostgreSQL, not MongoDB

**Decision.** Postgres 16 for everything.

**Why.** The domain is relational to its core: recipe → item → ingredient →
nutrient, resolved recursively. The nutrition resolver is a graph walk, which is
a recursive CTE in Postgres and application-side assembly in a document store.
Orders, payments, inventory and wallet debits need real ACID; "eventually
consistent" is the wrong answer when a customer has been charged. JSONB covers
the one genuinely schemaless part (the micronutrient map) without a second
engine. And one database is cheaper to self-host, back up and reason about than
two.

**Cost accepted.** No horizontal write scaling. Irrelevant for years at this
volume.

---

## ADR-003 — Composition stored per 100 g raw; yields applied at calculation time

**Decision.** `ingredient_nutrient.amount_per_100g` is always per 100 g of
*edible raw* weight. Weight change from cooking lives in `ingredient_yield`.
`recipe_item.basis` declares whether a quantity is `RAW` or `COOKED`.

**Why.** Cooking moves water, not nutrients. Storing "per 100 g cooked" would
mean a separate composition row per cooking method, and every recipe edit would
risk mixing bases. One raw row plus a yield factor is the only arrangement that
stays correct as recipes change.

This is the most consequential decision in the schema. Mis-stating raw versus
cooked weight is the single most common cause of wrong restaurant macro claims,
and it is a 2.5× error on rice.

**Consequence.** A `COOKED` quantity with no yield factor throws
(`MissingYieldFactorException`) rather than defaulting to 1.0. A loud failure at
recipe-save time is far cheaper than a quietly wrong number on a printed card.

**Deliberately not modelled:** nutrient *retention* factors (heat destroys
vitamin C and folate). Irrelevant to the four macros that drive this menu. If
added, it belongs as a `(cooking_method, nutrient_code)` lookup applied *after*
the yield conversion — never folded into `yield_factor`.

---

## ADR-004 — Compute nutrition on write, cache in `recipe_nutrition`

**Decision.** Resolve the recipe tree when a recipe is saved. Store per-serving
and per-100 g figures, plus an `input_hash` fingerprint. The public menu reads
one indexed row per dish.

**Why.** The menu is the hottest page in the system and a recursive walk per
page view is the wrong shape. Recipes change a few times a week; menus are read
thousands of times a day.

**Invalidation.** `recipes_depending_on_ingredient()` walks the component graph
upward and marks dependents stale. At a few hundred recipes, recompute-all-
affected is milliseconds — no dependency materialisation needed.

**Cross-check.** The resolver exists twice: Java (`NutritionCalculator`) and SQL
(`docs/verify_schema.sql`). Both are asserted against the same hand-calculated
demo recipe. Two independent implementations agreeing is cheap insurance on the
one calculation the business is named after.

---

## ADR-005 — Verification gated by a check constraint

**Decision.** `recipe.status = 'VERIFIED'` is rejected unless `verified_by` and
`verified_at` are both set.

**Why.** The nutritionist review is the thing that makes the macro claims
defensible — commercially and under FSS (Labelling and Display) Regulations
2020. A process everyone agrees to follow decays the first busy week. A check
constraint does not.

Same reasoning for the `PLACEHOLDER_VERIFY` and `ESTIMATE` markers: a
half-seeded database should be unable to ship invented percentages to a
customer.

---

## ADR-006 — Order nutrition will be snapshotted, not referenced (MVP 2)

**Decision, recorded now, implemented in MVP 2.** When an order line is created,
copy the computed nutrition onto the line rather than pointing at
`recipe_nutrition`.

**Why.** Recipes get tweaked. An order placed in March must still show what the
customer was actually told in March. A nutritional claim has to be reproducible
after the fact, which a live foreign key cannot give you.

Shape:

```sql
order_line (
    ...
    recipe_id            bigint not null references recipe (id),
    recipe_version_hash  text   not null,   -- the input_hash at time of order
    nutrition_snapshot   jsonb  not null,   -- what the customer was shown
    rda_profile_code     text   not null    -- the basis the %RDA used
)
```

---

## ADR-007 — UPI as the primary payment rail

**Decision.** Razorpay, with UPI presented first and cards second.

**Why.** UPI P2M carries no MDR; cards cost roughly 2%. On ₹5L monthly revenue
that gap is about ₹10,000 a month — real money against a ₹52,000 EMI. Verify
current rates at integration time; they move.

---

## ADR-008 — PWA, not a native app

**Decision.** Installable PWA. One codebase, no app store, no React Native.

**Why.** Gym-goers order on phones, but nothing here needs native APIs. A PWA
installs to the home screen, caches the menu offline — useful in a gym basement
— and supports push for order status. Revisit only if push reliability on iOS
becomes a real constraint, not a theoretical one.

---

## ADR-009 — Controllers live in `web`, contracts live in `api`

**Decision.** Each module's REST controllers sit in `web`. `api` holds only what
other modules may use: interfaces, records and events. Services implement those
interfaces.

**Why.** The original layer rule put controllers in `api` and let nothing depend
on it, which also banned the cross-module calls `api` exists for.

---

## Deliberately absent

Kept out until there is evidence of need, so the list is also a record of what
*not* to add on a slow afternoon:

| Not using | Why | Reconsider when |
|---|---|---|
| Kafka | Subscription generation and prep lists are cron-shaped, not stream-shaped. `@Scheduled` + a job table covers it at ~2 GB less RAM. | Multi-outlet event fan-out |
| Kubernetes | One VPS, one compose file. | Three outlets, or a real uptime SLA |
| Redis | Nothing is hot enough yet. | Phase 2, for OTP TTL and rate limiting (~30 MB) |
| Keycloak | ~1 GB RAM for features we do not use. Phone OTP + JWT is ~200 lines. | Third-party SSO, or staff RBAC gets complicated |
| Elasticsearch | Postgres full-text handles a few hundred dishes. | Never, probably |
| Recommendation ML | Rule-based tier matching is enough for years. | Thousands of users with order history |
| Separate analytics stack | Self-hosted Plausible or Umami, €0. | — |
| Admin CMS | A handful of React admin pages beats bolting on a framework. | — |
| Delivery rider tracking | Swiggy and Zomato already do it. | Own-fleet delivery |

---

## Running cost, single outlet

Roughly **₹2,500–3,000/month**: a 4 GB VPS in Mumbai or Bangalore, domain, SMS
OTP (~₹300 per 1,500 sends), nightly `pg_dump` to Cloudflare R2 — chosen over S3
for zero egress — plus Razorpay's per-transaction cut. Verify all of these at
the time; they are the numbers that move fastest in this document.

Move to managed Postgres when backup discipline becomes a genuine risk rather
than a chore. Move to Kubernetes when there is a reason. Not before.

---

## One open risk

The macro goal calculator planned for MVP 3 (Mifflin-St Jeor BMR → activity
multiplier → goal adjustment) produces personalised intake targets, which edges
toward dietary advice rather than food labelling.

Mitigation: output ranges rather than prescriptions, a visible disclaimer, and
the consulting nutritionist signing off on the formula and its bounds — the same
review that makes the menu macros defensible. Worth settling before the feature
is built, not after.
