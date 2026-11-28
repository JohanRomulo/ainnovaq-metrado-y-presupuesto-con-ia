CREATE TABLE users (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          varchar(150) NOT NULL,
    email         varchar(254) NOT NULL,
    password_hash varchar(100) NOT NULL,
    role          varchar(20)  NOT NULL,
    active        boolean      NOT NULL DEFAULT true,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMINISTRATOR', 'ARCHITECT'))
);

CREATE TABLE item_groups (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    parent_group_id bigint REFERENCES item_groups (id),
    code            varchar(30)  NOT NULL,
    name            varchar(255) NOT NULL,
    level           int          NOT NULL,
    CONSTRAINT uk_item_groups_code UNIQUE (code),
    CONSTRAINT ck_item_groups_level CHECK (level >= 1)
);
CREATE INDEX ix_item_groups_parent_group ON item_groups (parent_group_id);

CREATE TABLE work_items (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_group_id bigint       NOT NULL REFERENCES item_groups (id),
    internal_code varchar(30)  NOT NULL,
    catalog_code  varchar(30),
    name          varchar(255) NOT NULL,
    unit          varchar(20)  NOT NULL,
    active        boolean      NOT NULL DEFAULT true,
    CONSTRAINT uk_work_items_internal_code UNIQUE (internal_code)
);
CREATE INDEX ix_work_items_item_group ON work_items (item_group_id);
CREATE INDEX ix_work_items_catalog_code ON work_items (catalog_code);

CREATE TABLE unit_costs (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    work_item_id    bigint        NOT NULL REFERENCES work_items (id) ON DELETE CASCADE,
    catalog_code    varchar(30),
    date            date          NOT NULL,
    source          varchar(150),
    labor_cost      numeric(14,2) NOT NULL DEFAULT 0,
    materials_cost  numeric(14,2) NOT NULL DEFAULT 0,
    equipment_cost  numeric(14,2) NOT NULL DEFAULT 0,
    total_cost      numeric(14,2) NOT NULL,
    CONSTRAINT ck_unit_costs_non_negative CHECK (labor_cost >= 0 AND materials_cost >= 0
        AND equipment_cost >= 0 AND total_cost >= 0)
);
CREATE INDEX ix_unit_costs_work_item_date ON unit_costs (work_item_id, date DESC);

CREATE TABLE budget_parameters (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    waste_percentage    numeric(5,2) NOT NULL,
    overhead_percentage numeric(5,2) NOT NULL,
    profit_percentage   numeric(5,2) NOT NULL,
    vat_percentage      numeric(5,2) NOT NULL,
    effective_from      date         NOT NULL,
    CONSTRAINT uk_budget_parameters_effective_from UNIQUE (effective_from),
    CONSTRAINT ck_budget_parameters_range CHECK (
        waste_percentage BETWEEN 0 AND 100 AND overhead_percentage BETWEEN 0 AND 100
        AND profit_percentage BETWEEN 0 AND 100 AND vat_percentage BETWEEN 0 AND 100)
);

CREATE TABLE layer_block_mappings (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    work_item_id bigint REFERENCES work_items (id),
    name         varchar(100) NOT NULL,
    element_type varchar(40)  NOT NULL,
    applies_to   varchar(10)  NOT NULL DEFAULT 'BOTH',
    CONSTRAINT uk_layer_block_mappings_name UNIQUE (name),
    CONSTRAINT ck_layer_block_mappings_applies_to CHECK (applies_to IN ('LAYER', 'BLOCK', 'BOTH'))
);
CREATE INDEX ix_layer_block_mappings_work_item ON layer_block_mappings (work_item_id);

CREATE TABLE validation_rules (
    id                      bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    work_item_id            bigint REFERENCES work_items (id),
    description             text          NOT NULL,
    evaluated_field         varchar(50)   NOT NULL,
    operator                varchar(20)   NOT NULL,
    min_value               numeric(14,4),
    max_value               numeric(14,4),
    expected_unit           varchar(20),
    applicable_element      varchar(40),
    applicable_project_type varchar(20),
    alert_level             varchar(10)   NOT NULL,
    standard_reference      varchar(150),
    CONSTRAINT ck_validation_rules_operator
        CHECK (operator IN ('GREATER_OR_EQUAL', 'LESS_OR_EQUAL', 'BETWEEN', 'EQUAL_TO')),
    CONSTRAINT ck_validation_rules_alert_level CHECK (alert_level IN ('ERROR', 'WARNING')),
    CONSTRAINT ck_validation_rules_project_type
        CHECK (applicable_project_type IN ('SINGLE_FAMILY', 'MULTI_FAMILY', 'REMODELING')),
    CONSTRAINT ck_validation_rules_bounds CHECK (
        (operator = 'GREATER_OR_EQUAL' AND min_value IS NOT NULL)
        OR (operator = 'LESS_OR_EQUAL' AND max_value IS NOT NULL)
        OR (operator = 'EQUAL_TO' AND min_value IS NOT NULL)
        OR (operator = 'BETWEEN' AND min_value IS NOT NULL AND max_value IS NOT NULL
            AND min_value <= max_value))
);
CREATE INDEX ix_validation_rules_work_item ON validation_rules (work_item_id);

CREATE TABLE clients (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name              varchar(150) NOT NULL,
    identity_document varchar(11)  NOT NULL,
    email             varchar(254),
    phone             varchar(20),
    CONSTRAINT uk_clients_identity_document UNIQUE (identity_document),
    CONSTRAINT ck_clients_identity_document CHECK (identity_document ~ '^([0-9]{8}|[0-9]{11})$')
);

CREATE TABLE projects (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    client_id   bigint       NOT NULL REFERENCES clients (id),
    user_id     bigint       NOT NULL REFERENCES users (id),
    name        varchar(150) NOT NULL,
    type        varchar(20)  NOT NULL,
    floor_count int          NOT NULL,
    status      varchar(20)  NOT NULL DEFAULT 'IN_TAKEOFF',
    created_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_projects_type CHECK (type IN ('SINGLE_FAMILY', 'MULTI_FAMILY', 'REMODELING')),
    CONSTRAINT ck_projects_status CHECK (status IN ('IN_TAKEOFF', 'IN_BUDGET', 'DELIVERED')),
    CONSTRAINT ck_projects_floor_count CHECK (floor_count >= 1)
);
CREATE INDEX ix_projects_client ON projects (client_id);
CREATE INDEX ix_projects_user ON projects (user_id);

CREATE TABLE drawing_sets (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    project_id  bigint      NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    version     int         NOT NULL,
    uploaded_at timestamptz NOT NULL DEFAULT now(),
    description text,
    CONSTRAINT uk_drawing_sets_project_version UNIQUE (project_id, version),
    CONSTRAINT ck_drawing_sets_version CHECK (version >= 1)
);

CREATE TABLE drawings (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_set_id bigint       NOT NULL REFERENCES drawing_sets (id) ON DELETE CASCADE,
    file_name      varchar(255) NOT NULL,
    file_path      varchar(500) NOT NULL,
    file_hash      varchar(64)  NOT NULL,
    original_size  bigint       NOT NULL,
    stored_size    bigint       NOT NULL,
    unit           varchar(20),
    scale          varchar(30),
    CONSTRAINT ck_drawings_sizes CHECK (original_size >= 0 AND stored_size >= 0)
);
CREATE INDEX ix_drawings_drawing_set ON drawings (drawing_set_id);
CREATE INDEX ix_drawings_file_hash ON drawings (file_hash);

CREATE TABLE sheets (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_id bigint       NOT NULL REFERENCES drawings (id) ON DELETE CASCADE,
    code       varchar(30),
    name       varchar(255),
    discipline varchar(20),
    outline    text,
    confirmed  boolean      NOT NULL DEFAULT false,
    CONSTRAINT ck_sheets_discipline
        CHECK (discipline IN ('ARCHITECTURE', 'STRUCTURES', 'ELECTRICAL', 'PLUMBING'))
);
CREATE INDEX ix_sheets_drawing ON sheets (drawing_id);

CREATE TABLE drawing_views (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sheet_id    bigint       NOT NULL REFERENCES sheets (id) ON DELETE CASCADE,
    title       varchar(255),
    view_type   varchar(30)  NOT NULL DEFAULT 'OTHER',
    floor_level varchar(50),
    scale       varchar(30),
    outline     text,
    confidence  numeric(5,4),
    confirmed   boolean      NOT NULL DEFAULT false,
    CONSTRAINT ck_drawing_views_view_type CHECK (view_type IN ('ARCHITECTURE_PLAN', 'STRUCTURAL_PLAN',
        'FOUNDATION_PLAN', 'ELECTRICAL_PLAN', 'PLUMBING_PLAN', 'SECTION', 'ELEVATION', 'DETAIL',
        'SCHEDULE_LEGEND', 'OTHER')),
    CONSTRAINT ck_drawing_views_confidence CHECK (confidence BETWEEN 0 AND 1)
);
CREATE INDEX ix_drawing_views_sheet ON drawing_views (sheet_id);

CREATE TABLE detected_elements (
    id                     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_view_id        bigint        NOT NULL REFERENCES drawing_views (id) ON DELETE CASCADE,
    layer_block_mapping_id bigint REFERENCES layer_block_mappings (id) ON DELETE SET NULL,
    previous_element_id    bigint REFERENCES detected_elements (id) ON DELETE SET NULL,
    element_class          varchar(40)   NOT NULL,
    proposed_class         varchar(40)   NOT NULL,
    confidence             numeric(5,4)  NOT NULL,
    review_status          varchar(10)   NOT NULL,
    corrected              boolean       NOT NULL DEFAULT false,
    handles                text          NOT NULL,
    outline                text,
    base_quantity          numeric(14,4),
    base_unit              varchar(20),
    source_layer           varchar(255),
    block_name             varchar(255),
    change_status          varchar(10),
    geometry_hash          varchar(64),
    alternatives           text,
    CONSTRAINT ck_detected_elements_confidence CHECK (confidence BETWEEN 0 AND 1),
    CONSTRAINT ck_detected_elements_review_status CHECK (review_status IN ('OK', 'REVIEW', 'DOUBTFUL')),
    CONSTRAINT ck_detected_elements_change_status CHECK (change_status IN ('NEW', 'UNCHANGED', 'MODIFIED'))
);
CREATE INDEX ix_detected_elements_drawing_view ON detected_elements (drawing_view_id);
CREATE INDEX ix_detected_elements_layer_block_mapping ON detected_elements (layer_block_mapping_id);
CREATE INDEX ix_detected_elements_previous_element ON detected_elements (previous_element_id);
CREATE INDEX ix_detected_elements_geometry_hash ON detected_elements (geometry_hash);

CREATE TABLE element_parameters (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    detected_element_id bigint        NOT NULL REFERENCES detected_elements (id) ON DELETE CASCADE,
    height              numeric(14,4),
    thickness           numeric(14,4),
    floor_level         numeric(14,4),
    CONSTRAINT uk_element_parameters_detected_element UNIQUE (detected_element_id),
    CONSTRAINT ck_element_parameters_non_negative CHECK (height >= 0 AND thickness >= 0)
);

CREATE TABLE takeoffs (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_set_id bigint      NOT NULL REFERENCES drawing_sets (id) ON DELETE CASCADE,
    version        int         NOT NULL,
    status         varchar(10) NOT NULL DEFAULT 'PENDING',
    approved_at    timestamptz,
    CONSTRAINT uk_takeoffs_drawing_set_version UNIQUE (drawing_set_id, version),
    CONSTRAINT ck_takeoffs_version CHECK (version >= 1),
    CONSTRAINT ck_takeoffs_status CHECK (status IN ('PENDING', 'APPROVED')),
    CONSTRAINT ck_takeoffs_approved_at CHECK ((status = 'APPROVED') = (approved_at IS NOT NULL))
);

CREATE TABLE takeoff_items (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    takeoff_id    bigint        NOT NULL REFERENCES takeoffs (id) ON DELETE CASCADE,
    work_item_id  bigint        NOT NULL REFERENCES work_items (id),
    quantity      numeric(14,4) NOT NULL,
    unit          varchar(20)   NOT NULL,
    waste_applied numeric(5,2)  NOT NULL DEFAULT 0,
    CONSTRAINT ck_takeoff_items_quantity CHECK (quantity >= 0),
    CONSTRAINT ck_takeoff_items_waste CHECK (waste_applied BETWEEN 0 AND 100)
);
CREATE INDEX ix_takeoff_items_takeoff ON takeoff_items (takeoff_id);
CREATE INDEX ix_takeoff_items_work_item ON takeoff_items (work_item_id);

CREATE TABLE takeoff_item_elements (
    takeoff_item_id     bigint NOT NULL REFERENCES takeoff_items (id) ON DELETE CASCADE,
    detected_element_id bigint NOT NULL REFERENCES detected_elements (id) ON DELETE CASCADE,
    PRIMARY KEY (takeoff_item_id, detected_element_id)
);
CREATE INDEX ix_takeoff_item_elements_detected_element ON takeoff_item_elements (detected_element_id);

CREATE TABLE budgets (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    takeoff_id          bigint        NOT NULL REFERENCES takeoffs (id),
    budget_parameter_id bigint        NOT NULL REFERENCES budget_parameters (id),
    version             int           NOT NULL,
    generated_at        timestamptz   NOT NULL DEFAULT now(),
    direct_cost         numeric(14,2) NOT NULL,
    overhead_amount     numeric(14,2) NOT NULL,
    profit_amount       numeric(14,2) NOT NULL,
    total               numeric(14,2) NOT NULL,
    within_margin       boolean       NOT NULL,
    CONSTRAINT uk_budgets_takeoff UNIQUE (takeoff_id),
    CONSTRAINT ck_budgets_version CHECK (version >= 1),
    CONSTRAINT ck_budgets_amounts CHECK (direct_cost >= 0 AND overhead_amount >= 0 AND total >= 0)
);
CREATE INDEX ix_budgets_budget_parameter ON budgets (budget_parameter_id);

CREATE TABLE budget_chapters (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    budget_id         bigint       NOT NULL REFERENCES budgets (id) ON DELETE CASCADE,
    parent_chapter_id bigint REFERENCES budget_chapters (id) ON DELETE CASCADE,
    code              varchar(30)  NOT NULL,
    name              varchar(255) NOT NULL,
    level             int          NOT NULL,
    sort_order        int          NOT NULL DEFAULT 0,
    CONSTRAINT ck_budget_chapters_level CHECK (level >= 1)
);
CREATE INDEX ix_budget_chapters_budget ON budget_chapters (budget_id);
CREATE INDEX ix_budget_chapters_parent_chapter ON budget_chapters (parent_chapter_id);

CREATE TABLE budget_items (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    budget_chapter_id bigint        NOT NULL REFERENCES budget_chapters (id) ON DELETE CASCADE,
    takeoff_item_id   bigint        NOT NULL REFERENCES takeoff_items (id),
    unit_cost_id      bigint        NOT NULL REFERENCES unit_costs (id),
    quantity          numeric(14,4) NOT NULL,
    applied_unit_cost numeric(14,2) NOT NULL,
    subtotal          numeric(14,2) NOT NULL,
    CONSTRAINT uk_budget_items_takeoff_item UNIQUE (takeoff_item_id),
    CONSTRAINT ck_budget_items_non_negative CHECK (quantity >= 0 AND applied_unit_cost >= 0
        AND subtotal >= 0)
);
CREATE INDEX ix_budget_items_budget_chapter ON budget_items (budget_chapter_id);
CREATE INDEX ix_budget_items_unit_cost ON budget_items (unit_cost_id);
