-- =====================================================================
-- Schema verification. Run against a freshly migrated database:
--   psql -d macromeal -f docs/verify_schema.sql
--
-- Part A asserts the constraints actually bite.
-- Part B is a reference SQL implementation of the nutrition resolver, kept
-- deliberately independent of the Java one so the two can be cross-checked.
-- =====================================================================

\set ON_ERROR_STOP off
\pset format aligned

\echo '===== A. CONSTRAINT TESTS (every one must FAIL) ====='

\echo '-- A1: direct self-reference'
insert into recipe_item (recipe_id, component_recipe_id, quantity_g, basis)
select id, id, 10, 'COOKED' from recipe where slug = 'turmeric-yogurt-sauce';

\echo '-- A2: transitive cycle (sauce uses the bowl that uses the sauce)'
insert into recipe_item (recipe_id, component_recipe_id, quantity_g, basis)
select s.id, b.id, 10, 'COOKED'
from recipe s, recipe b
where s.slug = 'turmeric-yogurt-sauce' and b.slug = 'turmeric-chicken-rice-bowl';

\echo '-- A3: recipe_item pointing at both an ingredient and a component'
insert into recipe_item (recipe_id, ingredient_id, component_recipe_id, quantity_g, basis)
select b.id, i.id, s.id, 10, 'RAW'
from recipe b, recipe s, ingredient i
where b.slug = 'turmeric-chicken-rice-bowl'
  and s.slug = 'turmeric-yogurt-sauce'
  and i.slug = 'olive-oil';

\echo '-- A4: COOKED basis with no cooking method'
insert into recipe_item (recipe_id, ingredient_id, quantity_g, basis)
select r.id, i.id, 100, 'COOKED'
from recipe r, ingredient i
where r.slug = 'turmeric-chicken-rice-bowl' and i.slug = 'rice-white-raw';

\echo '-- A5: VERIFIED status with no named sign-off'
update recipe set status = 'VERIFIED' where slug = 'turmeric-chicken-rice-bowl';

\echo '-- A6: MENU_ITEM with no serving size'
insert into recipe (slug, name, kind, tier, yield_g, status)
values ('bad-item', 'No serving size', 'MENU_ITEM', 'CUT', 400, 'DRAFT');

\echo '-- A7: a second default RDA profile'
update rda_profile set is_default = true where code = 'ADULT_FEMALE_MODERATE';

\echo '-- A8: negative nutrient amount'
insert into ingredient_nutrient (ingredient_id, nutrient_code, amount_per_100g)
select id, 'sugar_g', -5 from ingredient where slug = 'olive-oil';

\echo ''
\echo '-- A9: a LEGITIMATE sign-off must succeed'
update recipe
   set status = 'VERIFIED', verified_by = 'R. Nair, RD', verified_at = now()
 where slug = 'turmeric-yogurt-sauce';
select slug, status, verified_by from recipe where slug = 'turmeric-yogurt-sauce';


\echo ''
\echo '===== B. RESOLVER — reference implementation ====='
\set ON_ERROR_STOP on

-- Flatten any recipe into (ingredient, raw grams), propagating a multiplier
-- down through component recipes. A component contributing 60 g out of its
-- own 300 g yield passes 0.20 to everything beneath it.
create or replace view resolved_recipe_ingredient as
with recursive flat (root_id, recipe_id, multiplier, depth) as (
    select r.id, r.id, 1.0::numeric, 0
      from recipe r
    union all
    select f.root_id,
           ri.component_recipe_id,
           f.multiplier * (ri.quantity_g / c.yield_g),
           f.depth + 1
      from flat f
      join recipe_item ri on ri.recipe_id = f.recipe_id
                         and ri.component_recipe_id is not null
      join recipe c on c.id = ri.component_recipe_id
     where f.depth < 10          -- belt and braces; the trigger prevents cycles
)
select f.root_id                                   as recipe_id,
       ri.ingredient_id,
       sum(
           f.multiplier *
           case ri.basis
               when 'RAW' then ri.quantity_g
               else ri.quantity_g / coalesce(iy.yield_factor, 1)
           end
       )                                           as raw_g
  from flat f
  join recipe_item ri on ri.recipe_id = f.recipe_id
                     and ri.ingredient_id is not null
  left join ingredient_yield iy on iy.ingredient_id  = ri.ingredient_id
                               and iy.cooking_method = ri.cooking_method
 group by f.root_id, ri.ingredient_id;

-- Totals per nutrient for the whole batch (recipe.yield_g).
create or replace view resolved_recipe_nutrient as
select rri.recipe_id,
       inut.nutrient_code,
       round(sum(inut.amount_per_100g * rri.raw_g / 100.0), 4) as amount
  from resolved_recipe_ingredient rri
  join ingredient_nutrient inut on inut.ingredient_id = rri.ingredient_id
 group by rri.recipe_id, inut.nutrient_code;


\echo ''
\echo '-- B1: flattened ingredient list for the bowl'
\echo '     expect chicken 150, rice 70 (175 cooked / 2.5), oil 10 (8 + 20% of 10), curd 56'
select i.slug, round(rri.raw_g, 3) as raw_g
  from resolved_recipe_ingredient rri
  join ingredient i on i.id = rri.ingredient_id
  join recipe r on r.id = rri.recipe_id
 where r.slug = 'turmeric-chicken-rice-bowl'
 order by i.slug;

\echo ''
\echo '-- B2: computed nutrition vs hand-calculated expectation'
with expected (nutrient_code, amount) as (
    values ('energy_kcal',    543.50::numeric),
           ('protein_g',       40.47::numeric),
           ('carbohydrate_g',  56.84::numeric),
           ('fat_g',           15.93::numeric)
)
select e.nutrient_code,
       e.amount                                   as expected,
       round(a.amount, 2)                         as computed,
       case when round(a.amount, 2) = e.amount then 'PASS' else 'FAIL' end as result
  from expected e
  join resolved_recipe_nutrient a on a.nutrient_code = e.nutrient_code
  join recipe r on r.id = a.recipe_id
 where r.slug = 'turmeric-chicken-rice-bowl'
 order by e.nutrient_code;

\echo ''
\echo '-- B3: the customer-facing card — per serving, with %RDA against the default profile'
select n.display_name,
       round(rn.amount * (r.serving_g / r.yield_g), 1) || ' ' || n.unit as per_serving,
       case when rr.amount is null then null
            else round(100 * rn.amount * (r.serving_g / r.yield_g) / rr.amount) || '%'
       end                                                              as rda_pct,
       rr.source                                                        as rda_source
  from resolved_recipe_nutrient rn
  join recipe r      on r.id = rn.recipe_id
  join nutrient n    on n.code = rn.nutrient_code
  left join rda_profile p   on p.is_default
  left join rda_reference rr on rr.profile_code = p.code
                            and rr.nutrient_code = rn.nutrient_code
 where r.slug = 'turmeric-chicken-rice-bowl'
   and n.is_published
 order by n.display_order;

\echo ''
\echo '-- B4: which recipes go stale if the curd composition changes'
select r.slug, r.kind
  from recipes_depending_on_ingredient(
         (select id from ingredient where slug = 'curd-whole-milk')) d
  join recipe r on r.id = d.recipe_id
 order by r.kind, r.slug;
