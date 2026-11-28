CREATE TABLE takeoff_rules (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    element_class        varchar(40)  NOT NULL,
    measure              varchar(100) NOT NULL,
    formula              varchar(40)  NOT NULL,
    item_group_code      varchar(30)  NOT NULL,
    unit                 varchar(20)  NOT NULL,
    default_catalog_code varchar(30),
    sort_order           int          NOT NULL DEFAULT 0,
    active               boolean      NOT NULL DEFAULT true,
    CONSTRAINT uk_takeoff_rules_class_measure UNIQUE (element_class, measure),
    CONSTRAINT ck_takeoff_rules_formula CHECK (formula IN ('PLAN_AREA_X_HEIGHT', 'PERIMETER_X_HEIGHT',
        'TWO_SIDES_LENGTH_X_HEIGHT', 'LENGTH_X_WIDTH_X_HEIGHT', 'BEAM_EXPOSED_SURFACE', 'WALL_AREA', 'WALL_TWO_FACES',
        'OPENING_AREA', 'LENGTH', 'COUNT'))
);

ALTER TABLE takeoff_items ADD COLUMN takeoff_rule_id bigint NOT NULL REFERENCES takeoff_rules (id);
CREATE INDEX ix_takeoff_items_takeoff_rule ON takeoff_items (takeoff_rule_id);

CREATE TABLE element_work_items (
    detected_element_id bigint NOT NULL REFERENCES detected_elements (id) ON DELETE CASCADE,
    takeoff_rule_id     bigint NOT NULL REFERENCES takeoff_rules (id) ON DELETE CASCADE,
    work_item_id        bigint NOT NULL REFERENCES work_items (id),
    PRIMARY KEY (detected_element_id, takeoff_rule_id)
);
CREATE INDEX ix_element_work_items_work_item ON element_work_items (work_item_id);

CREATE TABLE processing_jobs (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_set_id  bigint      NOT NULL REFERENCES drawing_sets (id) ON DELETE CASCADE,
    status          varchar(10) NOT NULL,
    total_files     int         NOT NULL,
    processed_files int         NOT NULL DEFAULT 0,
    error_message   text,
    started_at      timestamptz NOT NULL DEFAULT now(),
    finished_at     timestamptz,
    CONSTRAINT ck_processing_jobs_status CHECK (status IN ('RUNNING', 'DONE', 'FAILED'))
);
CREATE INDEX ix_processing_jobs_drawing_set ON processing_jobs (drawing_set_id, started_at DESC);

INSERT INTO takeoff_rules (element_class, measure, formula, item_group_code, unit, default_catalog_code, sort_order) VALUES
    ('COLUMN', 'Concreto', 'PLAN_AREA_X_HEIGHT', 'OE.2.3.7', 'M3', 'OE.2.3.7.36', 10),
    ('COLUMN', 'Encofrado', 'PERIMETER_X_HEIGHT', 'OE.2.3.7', 'M2', 'OE.2.3.7.81', 20),
    ('COLUMN', 'Tarrajeo', 'PERIMETER_X_HEIGHT', 'OE.3.2.5', 'M2', 'OE.3.2.5.11', 30),
    ('SHEAR_WALL', 'Concreto', 'PLAN_AREA_X_HEIGHT', 'OE.2.3.6.2', 'M3', 'OE.2.3.6.2.36', 40),
    ('SHEAR_WALL', 'Encofrado', 'TWO_SIDES_LENGTH_X_HEIGHT', 'OE.2.3.6.2', 'M2', 'OE.2.3.6.2.81', 50),
    ('BEAM', 'Concreto', 'LENGTH_X_WIDTH_X_HEIGHT', 'OE.2.3.8', 'M3', 'OE.2.3.8.36', 60),
    ('BEAM', 'Encofrado', 'BEAM_EXPOSED_SURFACE', 'OE.2.3.8', 'M2', 'OE.2.3.8.81', 70),
    ('BEAM', 'Tarrajeo', 'BEAM_EXPOSED_SURFACE', 'OE.3.2.6', 'M2', 'OE.3.2.6.11', 80),
    ('FOOTING', 'Concreto', 'PLAN_AREA_X_HEIGHT', 'OE.2.3.2', 'M3', 'OE.2.3.2.36', 90),
    ('STRIP_FOUNDATION', 'Concreto', 'LENGTH_X_WIDTH_X_HEIGHT', 'OE.2.3.1', 'M3', 'OE.2.3.1.35', 100),
    ('RETAINING_WALL', 'Concreto', 'LENGTH_X_WIDTH_X_HEIGHT', 'OE.2.3.6.1', 'M3', 'OE.2.3.6.1.36', 110),
    ('RETAINING_WALL', 'Encofrado', 'TWO_SIDES_LENGTH_X_HEIGHT', 'OE.2.3.6.1', 'M2', 'OE.2.3.6.1.81', 120),
    ('WALL', 'Muro', 'WALL_AREA', 'OE.3.1', 'M2', 'OE.3.1.1.12', 130),
    ('WALL', 'Tarrajeo', 'WALL_TWO_FACES', 'OE.3.2.2', 'M2', 'OE.3.2.2.11', 140),
    ('DOOR', 'Puerta', 'OPENING_AREA', 'OE.3.7.1', 'M2', 'OE.3.7.1.11', 150),
    ('WINDOW', 'Ventana', 'OPENING_AREA', 'OE.3.7.2', 'M2', 'OE.3.7.2.11', 160),
    ('OUTLET', 'Salida de tomacorriente', 'COUNT', 'OE.5.2.1', 'PTO', 'OE.5.2.1.51', 170),
    ('SWITCH', 'Salida de interruptor', 'COUNT', 'OE.5.2.1', 'PTO', 'OE.5.2.1.41', 180),
    ('LIGHT_POINT', 'Salida de techo', 'COUNT', 'OE.5.2.1', 'PTO', 'OE.5.2.1.11', 190),
    ('PANEL_BOARD', 'Tablero', 'COUNT', 'OE.5.2.6', 'PZA', 'OE.5.2.6.11', 200),
    ('ELECTRICAL_CONDUIT', 'Tubería eléctrica', 'LENGTH', 'OE.5.2.2', 'M', 'OE.5.2.2.12', 210),
    ('TOILET', 'Aparato sanitario', 'COUNT', 'OE.4.1.1', 'PZA', 'OE.4.1.1.11', 220),
    ('TOILET', 'Salida de desagüe', 'COUNT', 'OE.4.6.1', 'PTO', 'OE.4.6.1.12', 230),
    ('TOILET', 'Salida de agua fría', 'COUNT', 'OE.4.2.1', 'PTO', 'OE.4.2.1.11', 240),
    ('SINK', 'Aparato sanitario', 'COUNT', 'OE.4.1.1', 'PZA', 'OE.4.1.1.32', 250),
    ('SINK', 'Salida de desagüe', 'COUNT', 'OE.4.6.1', 'PTO', 'OE.4.6.1.11', 260),
    ('SINK', 'Salida de agua fría', 'COUNT', 'OE.4.2.1', 'PTO', 'OE.4.2.1.11', 270),
    ('SHOWER', 'Salida de agua fría', 'COUNT', 'OE.4.2.1', 'PTO', 'OE.4.2.1.11', 280),
    ('DRAIN_OR_CLEANOUT', 'Caja de registro', 'COUNT', 'OE.4.6.5', 'PZA', 'OE.4.6.5.11', 290),
    ('COLD_WATER_PIPE', 'Tubería de agua fría', 'LENGTH', 'OE.4.2.2', 'M', 'OE.4.2.2.21', 300),
    ('HOT_WATER_PIPE', 'Tubería de agua caliente', 'LENGTH', 'OE.4.3.2', 'M', 'OE.4.3.2.11', 310),
    ('DRAIN_PIPE', 'Tubería de desagüe', 'LENGTH', 'OE.4.6.2', 'M', 'OE.4.6.2.11', 320);
