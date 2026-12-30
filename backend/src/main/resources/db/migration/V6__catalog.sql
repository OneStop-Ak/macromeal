-- V6: what is for sale and at what price. Nutrition stays with the recipe.
create table menu_item (
    id           bigint  generated always as identity primary key,
    recipe_id    bigint  not null unique references recipe (id),
    description  text,
    price_paise  bigint  not null check (price_paise > 0),
    is_veg       boolean not null,
    is_available boolean not null default true,   -- sold out today
    is_published boolean not null default false,  -- on the menu at all
    sort_order   integer not null default 0
);

-- One choice in the build-your-own bowl: a fixed portion of a COMPONENT recipe.
create table flex_option (
    id           bigint        generated always as identity primary key,
    recipe_id    bigint        not null unique references recipe (id),
    flex_group   text          not null,
    portion_g    numeric(10,2) not null check (portion_g > 0),
    price_paise  bigint        not null check (price_paise >= 0),
    max_portions integer       not null default 2 check (max_portions between 1 and 5),
    is_veg       boolean       not null,
    is_available boolean       not null default true,
    constraint flex_option_group_chk
        check (flex_group in ('BASE', 'PROTEIN', 'VEGETABLE', 'SAUCE', 'TOPPING'))
);
