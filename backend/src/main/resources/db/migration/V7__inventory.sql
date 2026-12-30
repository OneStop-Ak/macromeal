-- V7: stock in raw grams. on_hand_g may go negative: the kitchen physically
-- cooked the food, so a miscount must not stop a paid order. A stock count fixes it.
create table stock_item (
    ingredient_id         bigint        primary key references ingredient (id),
    on_hand_g             numeric(14,3) not null default 0,
    reorder_level_g       numeric(14,3) not null default 0 check (reorder_level_g >= 0),
    avg_cost_paise_per_kg numeric(14,4) not null default 0 check (avg_cost_paise_per_kg >= 0)
);

-- Append-only history. Stock on hand is always the sum of these rows.
create table stock_movement (
    id            bigint        generated always as identity primary key,
    ingredient_id bigint        not null references stock_item (ingredient_id),
    kind          text          not null,
    quantity_g    numeric(14,3) not null,   -- signed: in is positive
    cost_paise    numeric(16,4) not null default 0,
    reference     text,
    created_at    timestamptz   not null,
    constraint stock_movement_kind_chk
        check (kind in ('PURCHASE', 'CONSUMPTION', 'REVERSAL', 'WASTAGE', 'ADJUSTMENT'))
);
create index stock_movement_ingredient_idx on stock_movement (ingredient_id, created_at desc);
-- An order can use, or give back, each ingredient once.
create unique index stock_movement_once_idx on stock_movement (reference, ingredient_id, kind)
    where kind in ('CONSUMPTION', 'REVERSAL');
