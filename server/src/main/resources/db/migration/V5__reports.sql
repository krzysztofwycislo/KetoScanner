create table app.report (
    id uuid primary key,
    kind text not null,
    barcode text not null,
    reason text,
    details text,
    expected_rating text,
    diet_mode text,
    photos text[] not null,
    install_id uuid not null,
    app_version_code integer,
    created_at timestamptz not null default now()
);
