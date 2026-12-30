-- V9: orders. Each line keeps a copy of what the customer was shown (ADR-006).
create table customer_order (
    id              bigint      generated always as identity primary key,
    user_id         bigint      not null references app_user (id),
    idempotency_key text        not null,
    source          text        not null,
    order_type      text        not null,
    status          text        not null,
    service_date    date        not null,
    address         text,
    note            text,
    subtotal_paise  bigint      not null check (subtotal_paise > 0),
    gst_paise       bigint      not null check (gst_paise >= 0),
    total_paise     bigint      not null,
    cogs_paise      bigint,
    cogs_complete   boolean,
    placed_at       timestamptz not null,
    updated_at      timestamptz not null,
    constraint order_source_chk check (source in ('APP', 'SUBSCRIPTION')),
    constraint order_type_chk   check (order_type in ('DINE_IN', 'PICKUP', 'DELIVERY')),
    constraint order_status_chk check (status in
        ('PENDING_PAYMENT', 'CONFIRMED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED')),
    constraint order_total_chk  check (total_paise = subtotal_paise + gst_paise),
    constraint order_delivery_needs_address_chk check (order_type <> 'DELIVERY' or address is not null),
    unique (user_id, idempotency_key)
);
create index customer_order_service_idx on customer_order (service_date, status);

create table order_line (
    id                  bigint  generated always as identity primary key,
    order_id            bigint  not null references customer_order (id) on delete cascade,
    name                text    not null,
    quantity            integer not null check (quantity > 0),
    unit_price_paise    bigint  not null check (unit_price_paise > 0),
    contents            jsonb   not null,   -- recipe portions in one unit
    nutrition_snapshot  jsonb   not null,   -- the card the customer was shown, per unit
    recipe_version_hash text    not null,
    rda_profile_code    text                -- null when no percentage was shown
);
create index order_line_order_idx on order_line (order_id);
