-- V10: prepaid wallet and recurring meals.
create table wallet_account (
    user_id       bigint primary key references app_user (id),
    balance_paise bigint not null default 0,
    constraint wallet_never_negative_chk check (balance_paise >= 0)
);

-- Append-only. The balance is always the sum of these rows.
create table wallet_entry (
    id                  bigint      generated always as identity primary key,
    user_id             bigint      not null references wallet_account (user_id),
    kind                text        not null,
    amount_paise        bigint      not null check (amount_paise <> 0),   -- signed
    balance_after_paise bigint      not null,
    reference           text        not null unique,   -- the same event can never be booked twice
    created_at          timestamptz not null,
    constraint wallet_entry_kind_chk check (kind in ('TOPUP', 'MEAL', 'REFUND')),
    constraint wallet_entry_sign_chk check ((kind = 'MEAL') = (amount_paise < 0))
);
create index wallet_entry_user_idx on wallet_entry (user_id, id desc);

create table wallet_topup (
    id           bigint      generated always as identity primary key,
    user_id      bigint      not null references app_user (id),
    amount_paise bigint      not null check (amount_paise > 0),
    created_at   timestamptz not null
);

create table subscription (
    id           bigint      generated always as identity primary key,
    user_id      bigint      not null references app_user (id),
    menu_item_id bigint      not null references menu_item (id),
    quantity     integer     not null check (quantity between 1 and 10),
    days_mask    integer     not null check (days_mask between 1 and 127),   -- bit 0 = Monday
    order_type   text        not null check (order_type in ('DINE_IN', 'PICKUP', 'DELIVERY')),
    address      text,
    status       text        not null default 'ACTIVE' check (status in ('ACTIVE', 'PAUSED', 'CANCELLED')),
    start_date   date        not null,
    created_at   timestamptz not null,
    constraint subscription_delivery_needs_address_chk check (order_type <> 'DELIVERY' or address is not null)
);
create index subscription_active_idx on subscription (start_date) where status = 'ACTIVE';

create table subscription_delivery (
    subscription_id bigint not null references subscription (id),
    delivery_date   date   not null,
    status          text   not null,
    order_id        bigint references customer_order (id),
    primary key (subscription_id, delivery_date),
    constraint subscription_delivery_status_chk check (status in
        ('PLACED', 'SKIPPED_BY_USER', 'LOW_BALANCE', 'UNAVAILABLE')),
    constraint subscription_delivery_order_chk check ((status = 'PLACED') = (order_id is not null))
);
