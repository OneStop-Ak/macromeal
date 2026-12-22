-- =====================================================================
-- V4 — Reference seed data.
--
-- ⚠️  READ THIS BEFORE ANY PUBLIC MENU GOES LIVE  ⚠️
--
-- The nutrient dictionary and cooking methods below are structural and
-- correct. The ingredient composition values and RDA amounts are ROUGH
-- PLACEHOLDERS, marked source = 'ESTIMATE' / 'PLACEHOLDER_VERIFY', present
-- only so the calculator has something to chew on end to end.
--
-- Before MVP 1 ships, replace them from the primary sources:
--   • Composition → ICMR-NIN, Indian Food Composition Tables (IFCT) 2017.
--     USDA values are wrong for Indian rice, dals and dairy varieties.
--   • RDA        → ICMR-NIN, Recommended Dietary Allowances and Estimated
--     Average Requirements for Indians, 2020.
-- Have the consulting nutritionist sign the replacement, set source and
-- verified_by/verified_at, and only then allow status = 'VERIFIED'.
-- =====================================================================

-- ---------- nutrient dictionary (structural — keep) ----------
insert into nutrient (code, display_name, unit, category, is_published, display_order) values
    ('energy_kcal',    'Energy',        'kcal', 'MACRO',    true,  10),
    ('protein_g',      'Protein',       'g',    'MACRO',    true,  20),
    ('carbohydrate_g', 'Carbohydrate',  'g',    'MACRO',    true,  30),
    ('sugar_g',        'of which sugars','g',   'MACRO',    true,  31),
    ('fiber_g',        'Dietary fibre', 'g',    'MACRO',    true,  32),
    ('fat_g',          'Total fat',     'g',    'MACRO',    true,  40),
    ('saturated_fat_g','of which saturates','g','MACRO',    true,  41),
    ('sodium_mg',      'Sodium',        'mg',   'MINERAL',  true,  50),
    ('iron_mg',        'Iron',          'mg',   'MINERAL',  true,  60),
    ('calcium_mg',     'Calcium',       'mg',   'MINERAL',  true,  61),
    ('zinc_mg',        'Zinc',          'mg',   'MINERAL',  true,  62),
    ('vitamin_d_mcg',  'Vitamin D',     'mcg',  'VITAMIN',  true,  70),
    ('vitamin_c_mg',   'Vitamin C',     'mg',   'VITAMIN',  true,  71);

-- ---------- cooking methods (structural — keep) ----------
insert into cooking_method (code, display_name) values
    ('raw',       'Raw / no cooking'),
    ('boiled',    'Boiled'),
    ('steamed',   'Steamed'),
    ('grilled',   'Grilled'),
    ('pan_fried', 'Pan fried'),
    ('baked',     'Baked'),
    ('sauteed',   'Sautéed');

-- ---------- RDA profiles ----------
-- One declared default for anonymous menu visitors. The nutrition card must
-- print display_name next to any % figure it shows.
insert into rda_profile (code, display_name, sex, age_min, age_max, activity, is_default) values
    ('ADULT_MALE_MODERATE',   'Adult man, moderate activity',   'M', 19, 59, 'MODERATE', true),
    ('ADULT_FEMALE_MODERATE', 'Adult woman, moderate activity', 'F', 19, 59, 'MODERATE', false),
    ('ADULT_MALE_HEAVY',      'Adult man, heavy activity',      'M', 19, 59, 'HEAVY',    false),
    ('ADULT_FEMALE_HEAVY',    'Adult woman, heavy activity',    'F', 19, 59, 'HEAVY',    false);

-- ⚠️ PLACEHOLDER VALUES — replace from ICMR-NIN RDA 2020 before publishing.
insert into rda_reference (profile_code, nutrient_code, amount, source) values
    ('ADULT_MALE_MODERATE', 'energy_kcal',    2500, 'PLACEHOLDER_VERIFY'),
    ('ADULT_MALE_MODERATE', 'protein_g',        55, 'PLACEHOLDER_VERIFY'),
    ('ADULT_MALE_MODERATE', 'carbohydrate_g',  300, 'PLACEHOLDER_VERIFY'),
    ('ADULT_MALE_MODERATE', 'fat_g',            70, 'PLACEHOLDER_VERIFY'),
    ('ADULT_MALE_MODERATE', 'fiber_g',          30, 'PLACEHOLDER_VERIFY'),
    ('ADULT_MALE_MODERATE', 'iron_mg',          19, 'PLACEHOLDER_VERIFY'),
    ('ADULT_MALE_MODERATE', 'calcium_mg',     1000, 'PLACEHOLDER_VERIFY'),
    ('ADULT_MALE_MODERATE', 'zinc_mg',          17, 'PLACEHOLDER_VERIFY');


-- =====================================================================
-- DEMO DATA — one nested recipe, so `make verify` can prove the resolver
-- handles components and COOKED-basis quantities. Safe to delete.
-- =====================================================================

-- ⚠️ ESTIMATE values. Per 100 g edible RAW weight.
insert into ingredient (slug, name, food_group, source) values
    ('chicken-breast-skinless', 'Chicken breast, skinless', 'Poultry',  'ESTIMATE'),
    ('rice-white-raw',          'Rice, white, polished',    'Cereals',  'ESTIMATE'),
    ('curd-whole-milk',         'Curd (dahi), whole milk',  'Dairy',    'ESTIMATE'),
    ('olive-oil',               'Olive oil',                'Fats',     'ESTIMATE');

insert into ingredient_nutrient (ingredient_id, nutrient_code, amount_per_100g)
select i.id, v.code, v.amt
from ingredient i
join (values
    ('chicken-breast-skinless', 'energy_kcal',    120.0),
    ('chicken-breast-skinless', 'protein_g',       22.5),
    ('chicken-breast-skinless', 'carbohydrate_g',   0.0),
    ('chicken-breast-skinless', 'fat_g',            2.6),
    ('chicken-breast-skinless', 'iron_mg',          0.7),

    ('rice-white-raw',          'energy_kcal',    345.0),
    ('rice-white-raw',          'protein_g',        6.8),
    ('rice-white-raw',          'carbohydrate_g',  78.0),
    ('rice-white-raw',          'fat_g',            0.5),
    ('rice-white-raw',          'fiber_g',          0.6),

    ('curd-whole-milk',         'energy_kcal',     60.0),
    ('curd-whole-milk',         'protein_g',        3.5),
    ('curd-whole-milk',         'carbohydrate_g',   4.0),
    ('curd-whole-milk',         'fat_g',            3.0),
    ('curd-whole-milk',         'calcium_mg',     149.0),

    ('olive-oil',               'energy_kcal',    884.0),
    ('olive-oil',               'protein_g',        0.0),
    ('olive-oil',               'carbohydrate_g',   0.0),
    ('olive-oil',               'fat_g',          100.0)
) as v(slug, code, amt) on v.slug = i.slug;

insert into ingredient_yield (ingredient_id, cooking_method, yield_factor, note)
select i.id, v.method, v.factor, v.note
from ingredient i
join (values
    ('chicken-breast-skinless', 'grilled', 0.700, 'loses ~30% moisture on a hot grill'),
    ('chicken-breast-skinless', 'boiled',  0.750, null),
    ('rice-white-raw',          'boiled',  2.500, 'absorbs water; 100 g raw -> ~250 g cooked'),
    ('curd-whole-milk',         'raw',     1.000, null),
    ('olive-oil',               'raw',     1.000, null)
) as v(slug, method, factor, note) on v.slug = i.slug;

-- A COMPONENT: one 300 g batch of sauce, reused across bowls.
insert into recipe (slug, name, kind, yield_g, method_note, status)
values ('turmeric-yogurt-sauce', 'Turmeric yogurt sauce', 'COMPONENT', 300,
        'Whisk curd smooth, fold in turmeric and oil. Makes ~300 g.', 'DRAFT');

insert into recipe_item (recipe_id, ingredient_id, quantity_g, basis, cooking_method, sort_order)
select r.id, i.id, v.qty, v.basis, v.method, v.ord
from recipe r
join (values
    ('curd-whole-milk', 280.0, 'RAW', null, 1),
    ('olive-oil',        10.0, 'RAW', null, 2)
) as v(slug, qty, basis, method, ord) on true
join ingredient i on i.slug = v.slug
where r.slug = 'turmeric-yogurt-sauce';

-- A MENU_ITEM that uses the component, and states rice as a COOKED weight
-- so the resolver has to convert it back through the 2.5 yield factor.
insert into recipe (slug, name, kind, tier, yield_g, serving_g, status)
values ('turmeric-chicken-rice-bowl', 'Turmeric Chicken Rice Bowl',
        'MENU_ITEM', 'BUILD', 450, 450, 'DRAFT');

insert into recipe_item (recipe_id, ingredient_id, quantity_g, basis, cooking_method, sort_order)
select r.id, i.id, v.qty, v.basis, v.method, v.ord
from recipe r
join (values
    ('chicken-breast-skinless', 150.0, 'RAW',    null,     1),
    ('rice-white-raw',          175.0, 'COOKED', 'boiled', 2),
    ('olive-oil',                 8.0, 'RAW',    null,     3)
) as v(slug, qty, basis, method, ord) on true
join ingredient i on i.slug = v.slug
where r.slug = 'turmeric-chicken-rice-bowl';

insert into recipe_item (recipe_id, component_recipe_id, quantity_g, basis, sort_order)
select parent.id, child.id, 60.0, 'COOKED', 4
from recipe parent, recipe child
where parent.slug = 'turmeric-chicken-rice-bowl'
  and child.slug  = 'turmeric-yogurt-sauce';
