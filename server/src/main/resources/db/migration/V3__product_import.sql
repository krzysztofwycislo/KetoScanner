alter table products.product
    add column imported_at timestamptz,
    add column source_modified_at timestamptz;

create table products.import_run (
    id bigint generated always as identity primary key,
    kind text not null,
    source text not null,
    source_version text,
    status text not null,
    started_at timestamptz not null,
    finished_at timestamptz,
    failure text,
    lines_read bigint not null default 0,
    malformed bigint not null default 0,
    not_food bigint not null default 0,
    invalid_barcode bigint not null default 0,
    outside_market bigint not null default 0,
    duplicates bigint not null default 0,
    selected bigint not null default 0,
    selected_with_macros bigint not null default 0,
    saved bigint not null default 0,
    created_at timestamptz not null default now()
);
