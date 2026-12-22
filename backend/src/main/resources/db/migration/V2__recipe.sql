-- =====================================================================
-- V2 — Recipes, their composition tree, and cached computed nutrition.
--
-- A recipe is either a MENU_ITEM (sold to a customer) or a COMPONENT
-- (a sauce, spice blend or cooked base reused across several menu items).
-- recipe_item can point at an ingredient OR at another recipe, which is what
-- makes components work: fix the peanut sauce once, every bowl using it
-- recomputes.
-- =====================================================================

create table recipe (
    id          bigint        generated always as identity primary key,
    slug        text          not null unique,
    name        text          not null,
    kind        text          not null,
    tier        text,

    -- yield_g is the FINISHED weight this recipe produces (after cooking).
    -- serving_g is what one customer receives. For a batch of 4 bowls,
    -- yield_g = 1800 and serving_g = 450.
    yield_g     numeric(10,2) not null check (yield_g > 0),
    serving_g   numeric(10,2) check (serving_g > 0),

    method_note text,

    status      text          not null default 'DRAFT',
    verified_by text,
    verified_at timestamptz,

    created_at  timestamptz   not null default now(),
    updated_at  timestamptz   not null default now(),

    constraint recipe_kind_chk
        check (kind in ('MENU_ITEM', 'COMPONENT')),
    constraint recipe_tier_chk
        check (tier is null or tier in ('CUT', 'BUILD', 'MAINTAIN', 'FLEX')),
    constraint recipe_status_chk
        check (status in ('DRAFT', 'PENDING_REVIEW', 'VERIFIED', 'ARCHIVED')),

    -- anything sold must declare how much a customer gets and which goal it serves
    constraint recipe_menu_item_is_servable_chk
        check (kind <> 'MENU_ITEM' or (serving_g is not null and tier is not null)),

    -- Nothing reaches a customer without a named human signing off on it.
    -- This is the nutritionist review gate expressed as a constraint rather
    -- than a process everyone promises to follow.
    constraint recipe_verified_has_signoff_chk
        check (status <> 'VERIFIED'
               or (verified_by is not null and verified_at is not null))
);

comment on column recipe.serving_g is
    'Null for COMPONENT recipes — a sauce has no serving size of its own. '
    'Required for MENU_ITEM.';


create table recipe_item (
    id                  bigint        generated always as identity primary key,
    recipe_id           bigint        not null references recipe (id) on delete cascade,

    -- exactly one of these two is set
    ingredient_id       bigint        references ingredient (id),
    component_recipe_id bigint        references recipe (id),

    quantity_g          numeric(10,2) not null check (quantity_g > 0),

    -- Does quantity_g mean raw or cooked weight? "180 g rice" is ambiguous
    -- and the difference is a factor of 2.5. Forcing the author to say which
    -- is the whole point of this column.
    basis               text          not null default 'RAW',
    cooking_method      text          references cooking_method (code),

    sort_order          integer       not null default 0,

    constraint recipe_item_basis_chk
        check (basis in ('RAW', 'COOKED')),
    constraint recipe_item_one_target_chk
        check ((ingredient_id is not null)::int
             + (component_recipe_id is not null)::int = 1),
    constraint recipe_item_no_self_chk
        check (component_recipe_id is null or component_recipe_id <> recipe_id),
    -- a cooked weight is meaningless unless we know how it was cooked
    constraint recipe_item_cooked_needs_method_chk
        check (basis = 'RAW'
               or component_recipe_id is not null
               or cooking_method is not null)
);

create index recipe_item_recipe_idx     on recipe_item (recipe_id);
create index recipe_item_ingredient_idx  on recipe_item (ingredient_id)
    where ingredient_id is not null;
create index recipe_item_component_idx   on recipe_item (component_recipe_id)
    where component_recipe_id is not null;


-- ---------------------------------------------------------------------
-- Cycle guard. A → B → A would make the nutrition resolver recurse forever.
-- The self-reference CHECK above catches only the trivial case, so the
-- transitive one needs a trigger.
-- ---------------------------------------------------------------------
create or replace function assert_no_recipe_cycle() returns trigger
    language plpgsql as
$$
begin
    if new.component_recipe_id is null then
        return new;
    end if;

    -- Walk down from the proposed child. If we can reach the proposed parent,
    -- the new edge closes a loop.
    if exists (
        with recursive reachable (id) as (
            select new.component_recipe_id
            union
            select ri.component_recipe_id
              from recipe_item ri
              join reachable r on ri.recipe_id = r.id
             where ri.component_recipe_id is not null
        )
        select 1 from reachable where id = new.recipe_id
    ) then
        raise exception
            'recipe % cannot use recipe % as a component: that closes a cycle',
            new.recipe_id, new.component_recipe_id
            using errcode = '23514';
    end if;

    return new;
end;
$$;

create trigger recipe_item_no_cycle
    before insert or update of recipe_id, component_recipe_id on recipe_item
    for each row execute function assert_no_recipe_cycle();


-- ---------------------------------------------------------------------
-- Computed nutrition, cached. Written on recipe save, never on read —
-- the public menu must be one indexed query, not a recursive walk per visit.
-- ---------------------------------------------------------------------
create table recipe_nutrition (
    recipe_id      bigint        primary key references recipe (id) on delete cascade,
    computed_at    timestamptz   not null default now(),

    -- fingerprint of the fully resolved input tree (ingredient ids, their
    -- composition, quantities, yields). Lets you detect staleness without
    -- re-running the calculation.
    input_hash     text          not null,

    -- every tracked nutrient, including micros: { "protein_g": 42.1, ... }
    per_serving    jsonb         not null,
    per_100g       jsonb         not null,

    -- the four that drive menu display, filtering and sorting — pulled out
    -- flat so the menu query never has to reach into JSONB
    energy_kcal    numeric(10,2) not null,
    protein_g      numeric(10,2) not null,
    carbohydrate_g numeric(10,2) not null,
    fat_g          numeric(10,2) not null,
    fiber_g        numeric(10,2),

    -- set by the invalidation query when an upstream ingredient changes
    is_stale       boolean       not null default false
);

create index recipe_nutrition_protein_idx on recipe_nutrition (protein_g desc);
create index recipe_nutrition_stale_idx   on recipe_nutrition (recipe_id)
    where is_stale;


-- ---------------------------------------------------------------------
-- Which recipes must be recomputed after an ingredient's composition changes?
-- Walks the component graph upward to every affected menu item.
-- ---------------------------------------------------------------------
create or replace function recipes_depending_on_ingredient(p_ingredient_id bigint)
    returns table (recipe_id bigint)
    language sql stable as
$$
    with recursive affected (id) as (
        select ri.recipe_id
          from recipe_item ri
         where ri.ingredient_id = p_ingredient_id
        union
        select ri.recipe_id
          from recipe_item ri
          join affected a on ri.component_recipe_id = a.id
    )
    select id from affected;
$$;
