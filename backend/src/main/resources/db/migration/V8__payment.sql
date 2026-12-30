-- V8: money coming in through the gateway. Amounts are paise, never decimals.
create table payment (
    id                 bigint      generated always as identity primary key,
    purpose            text        not null,
    reference_id       bigint      not null,   -- order id or wallet top-up id
    user_id            bigint      not null references app_user (id),
    amount_paise       bigint      not null check (amount_paise > 0),
    status             text        not null default 'CREATED',
    gateway_order_id   text        not null unique,
    gateway_payment_id text        unique,
    created_at         timestamptz not null,
    captured_at        timestamptz,
    refunded_at        timestamptz,
    constraint payment_purpose_chk check (purpose in ('ORDER', 'WALLET_TOPUP')),
    constraint payment_status_chk
        check (status in ('CREATED', 'CAPTURED', 'REFUND_PENDING', 'REFUNDED')),
    constraint payment_captured_has_id_chk
        check (status = 'CREATED' or gateway_payment_id is not null),
    unique (purpose, reference_id)
);
create index payment_refund_pending_idx on payment (id) where status = 'REFUND_PENDING';
