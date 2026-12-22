-- =====================================================================
-- V3 — RDA reference profiles.
--
-- The menu shows "% RDA" to a visitor who has told you nothing about
-- themselves, so there must be a declared default reference profile and the
-- nutrition card must state which one it used. Under FSS (Labelling and
-- Display) Regulations 2020 the reference basis is part of the claim, not a
-- footnote — a bare "84% RDA" with no stated basis is not a complete
-- disclosure.
-- =====================================================================

create table rda_profile (
    code         text    primary key,
    display_name text    not null,
    sex          text,
    age_min      integer,
    age_max      integer,
    activity     text,
    is_default   boolean not null default false,

    constraint rda_profile_sex_chk
        check (sex is null or sex in ('M', 'F')),
    constraint rda_profile_activity_chk
        check (activity is null or activity in ('SEDENTARY', 'MODERATE', 'HEAVY')),
    constraint rda_profile_age_order_chk
        check (age_min is null or age_max is null or age_min <= age_max)
);

-- Exactly one profile may be the default the public menu falls back to.
create unique index rda_profile_single_default_idx
    on rda_profile ((true)) where is_default;


create table rda_reference (
    profile_code  text          not null references rda_profile (code),
    nutrient_code text          not null references nutrient (code),
    amount        numeric(12,4) not null check (amount > 0),
    source        text          not null,

    primary key (profile_code, nutrient_code)
);

comment on column rda_reference.source is
    'Cite the exact document, e.g. ICMR_NIN_2020. Rows seeded as '
    'PLACEHOLDER_VERIFY are NOT real reference values — see V4.';

-- Guard: the publication check in NutritionService treats any nutrient whose
-- RDA row is still PLACEHOLDER_VERIFY as unpublishable, so a half-seeded
-- database cannot quietly ship invented percentages to a customer.
create index rda_reference_placeholder_idx on rda_reference (profile_code)
    where source = 'PLACEHOLDER_VERIFY';
