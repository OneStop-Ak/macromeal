# MacroMeal

Macro-transparent healthy restaurant, Bangalore. Spring Boot + Postgres + React,
built as a modular monolith.

Phase 0 — the foundation and the nutrition engine schema. No features yet.

---

## Quickstart

```bash
cp .env.example .env          # change DB_PASSWORD
make db                       # Postgres 16 on :5432

cd backend
mvn wrapper:wrapper           # once, if you want ./mvnw pinned in the repo
mvn spring-boot:run           # Flyway applies V1..V4 on boot
```

Verify the schema does what it claims:

```bash
make verify
```

Expect: eight constraint tests that all fail (they are meant to), one
legitimate sign-off that succeeds, and the resolver reproducing the
hand-calculated figures for the demo recipe.

---

## What is here

```
backend/
  src/main/java/in/macromeal/
    nutrition/        ← the engine. domain/ has no Spring or JPA imports.
    catalog/ ordering/ subscription/ inventory/ identity/   ← empty, boundaries only
    common/
  src/main/resources/db/migration/
    V1__nutrient_and_ingredient.sql
    V2__recipe.sql
    V3__rda_reference.sql
    V4__seed_reference_data.sql
  src/test/java/in/macromeal/
    nutrition/NutritionCalculatorTest.java
    architecture/ModuleBoundaryTest.java   ← keeps the monolith modular
frontend/             ← Vite + React + Tailwind + PWA shell
docs/
  architecture.md     ← decisions and what was deliberately left out
  verify_schema.sql   ← constraint tests + reference SQL resolver
```

---

## Before anything goes public

Three things in this repo are placeholders and must be replaced, in this order:

1. **Ingredient composition.** Everything in V4 is `source = 'ESTIMATE'`.
   Replace from ICMR-NIN **Indian Food Composition Tables (IFCT) 2017**. USDA
   values are wrong for Indian rice, dals and dairy.
2. **RDA reference values.** Seeded as `source = 'PLACEHOLDER_VERIFY'`. Replace
   from ICMR-NIN **RDA 2020**.
3. **Nutritionist sign-off.** `recipe.status = 'VERIFIED'` is rejected by a
   check constraint unless `verified_by` and `verified_at` are set. That gate is
   the point — do not drop the constraint to get a menu out.

Until all three are done, the menu shows amounts with no percentages.

---

## Three things to know about the schema

**Composition is stored per 100 g of raw weight. Always.** Cooking moves water,
not nutrients. 100 g of raw chicken is 70 g of grilled chicken with the same
protein in it. Yield factors live in `ingredient_yield` and are applied at
calculation time, never baked into the stored composition.

**`recipe_item.basis` is not optional detail.** "180 g rice" is ambiguous and
the ambiguity is a factor of 2.5. Every quantity declares `RAW` or `COOKED`, and
a `COOKED` quantity with no yield factor throws rather than silently assuming
1.0 — which would overstate the carbohydrate on that dish by 150%.

**Recipes nest.** A sauce is a `COMPONENT` recipe used by many `MENU_ITEM`
recipes. Fix the sauce once; everything above it recomputes. A trigger blocks
cycles, including transitive ones.

---

## Roadmap

| Phase | What ships | Weeks |
|---|---|---|
| **0** (this) | Compose, schema, module boundaries, nutrition engine | 2 |
| **1** | IFCT ingredient DB, admin recipe builder, public menu, QR cards | 4 |
| **2** | Cart, FLEX bowl builder with live macros, phone OTP, Razorpay (UPI-first), kitchen display | 4 |
| **3** | Accounts, macro goal calculator, subscriptions, prepaid wallet ledger | 4 |
| **4** | Inventory from recipe consumption, live COGS, prep lists, sales dashboard | 4 |
| **5** | Multi-outlet, ONDC, loyalty, referrals | Month 6+ |

MVP 1 ships the engine and the menu *before* ordering exists. The moment it is
live the physical restaurant has working QR nutrition cards and the nutritionist
has a tool to verify recipes in — value delivered with no ordering complexity.

---

## Conventions

- Flyway owns the schema. `ddl-auto: validate`, never `update`, in every environment.
- Integration tests run on real Postgres via Testcontainers. H2 cannot represent
  partial unique indexes, plpgsql triggers or recursive CTEs — all of which this
  schema depends on.
- `BigDecimal` for every nutrient figure. These numbers end up on a printed card.
- Money, when it arrives in MVP 2: minor units as `bigint`, never `double`.
