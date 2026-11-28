CREATE TABLE catalog_imports (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_name      varchar(255) NOT NULL,
    file_hash      varchar(64)  NOT NULL,
    source         varchar(150) NOT NULL,
    cost_date      date         NOT NULL,
    status         varchar(10)  NOT NULL DEFAULT 'PREVIEW',
    page_count     int          NOT NULL,
    created_at     timestamptz  NOT NULL DEFAULT now(),
    confirmed_at   timestamptz,
    created_groups int,
    updated_groups int,
    created_items  int,
    updated_items  int,
    created_costs  int,
    CONSTRAINT ck_catalog_imports_status CHECK (status IN ('PREVIEW', 'CONFIRMED'))
);
CREATE INDEX ix_catalog_imports_file_hash ON catalog_imports (file_hash);

CREATE TABLE catalog_import_rows (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    catalog_import_id bigint        NOT NULL REFERENCES catalog_imports (id) ON DELETE CASCADE,
    row_number        int           NOT NULL,
    page              int           NOT NULL,
    raw_code          varchar(40)   NOT NULL,
    code              varchar(30),
    kind              varchar(10)   NOT NULL,
    name              varchar(500)  NOT NULL,
    unit              varchar(20),
    total_cost        numeric(14,2),
    labor_cost        numeric(14,2),
    materials_cost    numeric(14,2),
    equipment_cost    numeric(14,2),
    included          boolean       NOT NULL,
    edited            boolean       NOT NULL DEFAULT false,
    warnings          text          NOT NULL DEFAULT '[]',
    CONSTRAINT uk_catalog_import_rows_number UNIQUE (catalog_import_id, row_number),
    CONSTRAINT ck_catalog_import_rows_kind CHECK (kind IN ('GROUP', 'WORK_ITEM'))
);
