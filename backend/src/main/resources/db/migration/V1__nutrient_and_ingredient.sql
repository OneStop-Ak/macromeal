-- =====================================================================
-- V1 — Nutrient dictionary, ingredients, composition, cooking yields.
--
-- STORAGE CONVENTION (the single most important rule in this schema):
--   Every ingredient's composition is stored per 100 g of EDIBLE RAW weight.
--   Cooking changes WEIGHT, not nutrient MASS. Water leaves (grilled chicken)
--   or enters (boiled rice); the protein does neither.
--   So we never store "per 100 g cooked" — we store raw composition once and
--   keep the weight conversion in ingredient_yield, applied at calculation time.
--
--   Getting this wrong is the #1 cause of inaccurate restaurant macro claims.
-- =====================================================================

create table nutrient (
    code          text    primary key,
    display_name  text    not null,
    unit          text    not null,
    category      text    not null,
    -- shown on the customer-facing nutrition card? micros we track internally
    -- but don't print stay false.
    is_published  boolean not null default true,
    display_order integer not null default 100,

    constraint nutrient_category_chk
        check (category in ('MACRO', 'VITAMIN', 'MINERAL', 'OTHER')),
    constraint nutrient_unit_chk
        check (unit in ('kcal', 'kJ', 'g', 'mg', 'mcg'))
);

comment on table nutrient is
    'Dictionary of trackable nutrients. These codes are the stable contract: they '
    'are referenced by ingredient_nutrient, rda_reference, and are the JSONB keys '
    'inside recipe_nutrition. Never rename a code in place — add a new one.';


create table cooking_method (
    code         text primary key,
    display_name text not null
);


create table ingredient (
    id           bigint      generated always as identity primary key,
    slug         text        not null unique,
    name         text        not null,
    food_group   text,
    -- only needed when a recipe quantity is written in ml (oils, milk, stock)
    density_g_ml numeric(8,3) check (density_g_ml > 0),

    -- provenance. ESTIMATE must never reach a published menu item; the
    -- nutrition service refuses to mark a recipe VERIFIED if it depends on one.
    source       text        not null,
    source_ref   text,
    verified_by  text,
    verified_at  timestamptz,

    is_active    boolean     not null default true,
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now(),

    constraint ingredient_source_chk
        check (source in ('IFCT_2017', 'PRODUCT_LABEL', 'LAB_REPORT', 'ESTIMATE'))
);

comment on column ingredient.source is
    'IFCT_2017 = ICMR-NIN Indian Food Composition Tables (use this for whole foods; '
    'USDA values are wrong for Indian varieties). PRODUCT_LABEL = packaged goods. '
    'LAB_REPORT = you paid for an assay. ESTIMATE = unverified, blocks publication.';

create index ingredient_name_idx on ingredient (name) where is_active;


create table ingredient_nutrient (
    ingredient_id   bigint        not null references ingredient (id) on delete cascade,
    nutrient_code   text          not null references nutrient (code),
    amount_per_100g numeric(12,4) not null check (amount_per_100g >= 0),

    primary key (ingredient_id, nutrient_code)
);


create table ingredient_yield (
    ingredient_id  bigint       not null references ingredient (id) on delete cascade,
    cooking_method text         not null references cooking_method (code),
    yield_factor   numeric(5,3) not null,
    note           text,

    primary key (ingredient_id, cooking_method),
    constraint ingredient_yield_factor_range_chk
        check (yield_factor > 0 and yield_factor <= 4)
);

comment on column ingredient_yield.yield_factor is
    'cooked weight / raw weight. 0.70 = chicken breast loses 30%% on a grill. '
    '2.50 = raw rice absorbs water. Used to convert a COOKED-basis recipe '
    'quantity back to the raw equivalent the composition table is keyed on.';

-- NOTE ON NUTRIENT RETENTION (deliberately NOT modelled yet):
--   Heat destroys some nutrients as well as moving water — vitamin C and folate
--   notably. That is a per-nutrient retention factor, separate from yield.
--   It is irrelevant to the four macros that drive this menu, so it is a later
--   refinement. If you add it, it belongs as a (cooking_method, nutrient_code)
--   lookup applied after the yield conversion — not folded into yield_factor.
