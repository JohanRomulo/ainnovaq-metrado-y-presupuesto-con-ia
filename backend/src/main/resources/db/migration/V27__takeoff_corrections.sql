CREATE TABLE element_measure_adjustments (
    detected_element_id bigint       NOT NULL REFERENCES detected_elements (id) ON DELETE CASCADE,
    takeoff_rule_id     bigint       NOT NULL REFERENCES takeoff_rules (id),
    excluded            boolean      NOT NULL DEFAULT false,
    sides               varchar(300),
    faces               int,
    ratio               numeric(10,2),
    changed_by          varchar(150),
    changed_at          timestamptz  NOT NULL DEFAULT now(),
    PRIMARY KEY (detected_element_id, takeoff_rule_id),
    CONSTRAINT ck_element_measure_adjustments_faces CHECK (faces IS NULL OR faces IN (1, 2)),
    CONSTRAINT ck_element_measure_adjustments_ratio CHECK (ratio IS NULL OR ratio > 0)
);

CREATE TABLE removed_takeoff_rules (
    drawing_set_id  bigint      NOT NULL REFERENCES drawing_sets (id) ON DELETE CASCADE,
    takeoff_rule_id bigint      NOT NULL REFERENCES takeoff_rules (id),
    changed_by      varchar(150),
    changed_at      timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (drawing_set_id, takeoff_rule_id)
);

CREATE TABLE added_takeoff_lines (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_set_id bigint       NOT NULL REFERENCES drawing_sets (id) ON DELETE CASCADE,
    work_item_id   bigint       NOT NULL REFERENCES work_items (id),
    formula        varchar(40)  NOT NULL,
    ratio          numeric(10,2),
    chapter_code   varchar(30)  NOT NULL,
    changed_by     varchar(150),
    changed_at     timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_added_takeoff_lines_ratio CHECK (formula <> 'STEEL_BY_RATIO' OR (ratio IS NOT NULL AND ratio > 0))
);
CREATE INDEX ix_added_takeoff_lines_drawing_set ON added_takeoff_lines (drawing_set_id);

CREATE TABLE added_takeoff_line_elements (
    added_takeoff_line_id bigint NOT NULL REFERENCES added_takeoff_lines (id) ON DELETE CASCADE,
    detected_element_id   bigint NOT NULL REFERENCES detected_elements (id) ON DELETE CASCADE,
    PRIMARY KEY (added_takeoff_line_id, detected_element_id)
);

CREATE TABLE support_rows (
    id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_set_id        bigint        NOT NULL REFERENCES drawing_sets (id) ON DELETE CASCADE,
    takeoff_rule_id       bigint        REFERENCES takeoff_rules (id),
    added_takeoff_line_id bigint        REFERENCES added_takeoff_lines (id) ON DELETE CASCADE,
    work_item_id          bigint        NOT NULL REFERENCES work_items (id),
    description           varchar(200)  NOT NULL,
    times                 int           NOT NULL,
    length                numeric(10,3),
    width                 numeric(10,3),
    height                numeric(10,3),
    kg_per_m              numeric(10,3),
    deduction             boolean       NOT NULL DEFAULT false,
    changed_by            varchar(150),
    changed_at            timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT ck_support_rows_line CHECK ((takeoff_rule_id IS NULL) <> (added_takeoff_line_id IS NULL)),
    CONSTRAINT ck_support_rows_times CHECK (times BETWEEN 1 AND 999),
    CONSTRAINT ck_support_rows_measures CHECK ((length IS NULL OR length > 0) AND (width IS NULL OR width > 0)
        AND (height IS NULL OR height > 0) AND (kg_per_m IS NULL OR kg_per_m > 0))
);
CREATE INDEX ix_support_rows_drawing_set ON support_rows (drawing_set_id);

ALTER TABLE takeoff_items ADD COLUMN calculated_quantity numeric(14,4);
ALTER TABLE takeoff_items ADD COLUMN removed boolean NOT NULL DEFAULT false;
ALTER TABLE takeoff_items ADD COLUMN added_takeoff_line_id bigint REFERENCES added_takeoff_lines (id) ON DELETE SET NULL;
ALTER TABLE takeoff_items ALTER COLUMN takeoff_rule_id DROP NOT NULL;
UPDATE takeoff_items SET calculated_quantity = quantity;

ALTER TABLE validation_rules ADD COLUMN measure varchar(100);
ALTER TABLE validation_rules ADD COLUMN denominator_element varchar(40);
ALTER TABLE validation_rules ADD COLUMN denominator_measure varchar(100);

INSERT INTO validation_rules (description, evaluated_field, operator, min_value, max_value, applicable_element,
                              measure, denominator_element, denominator_measure, alert_level, standard_reference) VALUES
    ('Tarrajeo de columnas no mayor que su encofrado', 'ITEM_RATIO', 'LESS_OR_EQUAL', NULL, 1.0, 'COLUMN',
     'Tarrajeo', 'COLUMN', 'Encofrado', 'ERROR', 'Norma Técnica de Metrados'),
    ('Tarrajeo de vigas no mayor que su encofrado', 'ITEM_RATIO', 'LESS_OR_EQUAL', NULL, 1.0, 'BEAM',
     'Tarrajeo', 'BEAM', 'Encofrado', 'ERROR', 'Norma Técnica de Metrados'),
    ('Tarrajeo de muros no mayor que sus dos caras', 'ITEM_RATIO', 'LESS_OR_EQUAL', NULL, 2.0, 'WALL',
     'Tarrajeo', 'WALL', 'Muro', 'ERROR', 'Norma Técnica de Metrados'),
    ('Columnas con concreto llevan encofrado', 'ITEM_RATIO', 'GREATER_OR_EQUAL', 1.0, NULL, 'COLUMN',
     'Encofrado', 'COLUMN', 'Concreto', 'ERROR', 'Norma Técnica de Metrados'),
    ('Vigas con concreto llevan encofrado', 'ITEM_RATIO', 'GREATER_OR_EQUAL', 1.0, NULL, 'BEAM',
     'Encofrado', 'BEAM', 'Concreto', 'ERROR', 'Norma Técnica de Metrados'),
    ('Piso terminado no mayor que el área techada', 'BUILT_AREA_INDICATOR', 'LESS_OR_EQUAL', NULL, 1.05, 'FLOOR',
     'Piso terminado', NULL, NULL, 'ERROR', 'Norma Técnica de Metrados'),
    ('Encofrado de columnas por m³ de concreto (habitual 6 a 20)', 'ITEM_RATIO', 'BETWEEN', 6, 20, 'COLUMN',
     'Encofrado', 'COLUMN', 'Concreto', 'WARNING', 'Práctica habitual (a validar con AINNOVAQ)'),
    ('Concreto por m² techado (habitual 0.15 a 0.35 m³/m²)', 'BUILT_AREA_INDICATOR', 'BETWEEN', 0.15, 0.35, NULL,
     'Concreto', NULL, NULL, 'WARNING', 'Práctica habitual (a validar con AINNOVAQ)'),
    ('Acero por m² techado (habitual 15 a 45 kg/m²)', 'BUILT_AREA_INDICATOR', 'BETWEEN', 15, 45, NULL,
     'Acero', NULL, NULL, 'WARNING', 'Práctica habitual (a validar con AINNOVAQ)'),
    ('Muro por m² techado (habitual 0.6 a 1.6 m²/m²)', 'BUILT_AREA_INDICATOR', 'BETWEEN', 0.6, 1.6, 'WALL',
     'Muro', NULL, NULL, 'WARNING', 'Práctica habitual (a validar con AINNOVAQ)'),
    ('Salidas de desagüe no menos que los aparatos sanitarios', 'ITEM_RATIO', 'GREATER_OR_EQUAL', 1.0, NULL, 'TOILET',
     'Salida de desagüe', 'TOILET', 'Aparato sanitario', 'WARNING', 'Práctica habitual (a validar con AINNOVAQ)');

INSERT INTO validation_rules (description, evaluated_field, operator, min_value, max_value, applicable_element,
                              measure, denominator_element, denominator_measure, alert_level, standard_reference)
SELECT 'Acero por m³ de concreto en ' || c.label || ' (habitual ' || trim_scale(r.ratio * 0.5) || ' a '
           || trim_scale(r.ratio * 2) || ' kg/m³)',
       'ITEM_RATIO', 'BETWEEN', r.ratio * 0.5, r.ratio * 2, r.element_class,
       'Acero', r.element_class, 'Concreto', 'WARNING', 'Práctica habitual (a validar con AINNOVAQ)'
FROM (SELECT DISTINCT ON (t.element_class) t.element_class, tr.ratio
      FROM takeoff_rules tr JOIN element_types t ON t.id = tr.element_type_id
      WHERE tr.measure = 'Acero' AND tr.formula = 'STEEL_BY_RATIO' ORDER BY t.element_class, t.is_default DESC) r
JOIN (VALUES ('COLUMN', 'columnas'), ('BEAM', 'vigas'), ('FOOTING', 'zapatas'),
             ('STRIP_FOUNDATION', 'cimientos corridos'), ('SHEAR_WALL', 'placas'),
             ('RETAINING_WALL', 'muros de contención')) AS c (element_class, label)
    ON c.element_class = r.element_class;
