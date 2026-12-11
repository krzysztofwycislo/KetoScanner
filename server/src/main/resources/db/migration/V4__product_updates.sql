alter table products.import_run
    add column covered_until timestamptz,
    add column removed bigint not null default 0;

create unlogged table products.import_selected (
    barcode text primary key,
    created_at timestamptz not null default now()
);
