-- V5: people who log in, and the one-time codes that let them.
create table app_user (
    id         bigint      generated always as identity primary key,
    phone      text        not null unique,
    name       text,
    role       text        not null default 'CUSTOMER',
    created_at timestamptz not null default now(),
    constraint app_user_phone_chk check (phone ~ '^\+91[6-9][0-9]{9}$'),
    constraint app_user_role_chk  check (role in ('CUSTOMER', 'STAFF', 'NUTRITIONIST', 'ADMIN'))
);

create table otp_challenge (
    id          uuid        primary key,
    phone       text        not null,
    code_hash   text        not null,   -- never the code itself
    attempts    integer     not null default 0,
    created_at  timestamptz not null,
    expires_at  timestamptz not null,
    consumed_at timestamptz
);
create index otp_challenge_phone_idx on otp_challenge (phone, created_at desc);
