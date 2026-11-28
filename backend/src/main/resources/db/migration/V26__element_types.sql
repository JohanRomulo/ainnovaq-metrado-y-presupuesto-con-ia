CREATE TABLE element_types (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code          varchar(60)  NOT NULL,
    element_class varchar(40)  NOT NULL,
    name          varchar(100) NOT NULL,
    is_default    boolean      NOT NULL DEFAULT false,
    sort_order    int          NOT NULL DEFAULT 0,
    CONSTRAINT uk_element_types_code UNIQUE (code)
);

CREATE UNIQUE INDEX uk_element_types_default ON element_types (element_class) WHERE is_default;

INSERT INTO element_types (code, element_class, name, is_default, sort_order)
SELECT DISTINCT element_class, element_class, 'General', true, 0
FROM takeoff_rules
WHERE element_class <> 'WALL';

INSERT INTO element_types (code, element_class, name, is_default, sort_order) VALUES
    ('WALL_BEARING_HEADER',      'WALL', 'Muro portante de cabeza',        false, 1),
    ('WALL_BEARING_STRETCHER',   'WALL', 'Muro portante de soga',          true,  2),
    ('WALL_PARTITION_HEADER',    'WALL', 'Tabique de pandereta de cabeza', false, 3),
    ('WALL_PARTITION_STRETCHER', 'WALL', 'Tabique de pandereta de soga',   false, 4),
    ('WALL_PARTITION_EDGE',      'WALL', 'Tabique de pandereta de canto',  false, 5);

ALTER TABLE takeoff_rules ADD COLUMN element_type_id bigint REFERENCES element_types (id);
ALTER TABLE takeoff_rules DROP CONSTRAINT uk_takeoff_rules_class_measure;
UPDATE takeoff_rules r
SET element_type_id = t.id
FROM element_types t
WHERE t.element_class = r.element_class AND t.is_default;

INSERT INTO takeoff_rules (element_type_id, element_class, measure, formula, item_group_code, unit,
                           default_catalog_code, ratio, chapter_code, sort_order, active)
SELECT t.id, r.element_class, r.measure, r.formula, r.item_group_code, r.unit,
       CASE WHEN r.formula = 'WALL_AREA' THEN
           CASE t.code
               WHEN 'WALL_BEARING_HEADER' THEN 'OE.3.1.1.11'
               WHEN 'WALL_PARTITION_HEADER' THEN 'OE.3.1.3.11'
               WHEN 'WALL_PARTITION_STRETCHER' THEN 'OE.3.1.3.12'
               WHEN 'WALL_PARTITION_EDGE' THEN 'OE.3.1.3.13'
           END
       ELSE r.default_catalog_code END,
       r.ratio, r.chapter_code, r.sort_order, r.active
FROM takeoff_rules r
JOIN element_types t ON t.element_class = 'WALL' AND NOT t.is_default
WHERE r.element_class = 'WALL';

ALTER TABLE takeoff_rules ALTER COLUMN element_type_id SET NOT NULL;
ALTER TABLE takeoff_rules DROP COLUMN element_class;
ALTER TABLE takeoff_rules ADD CONSTRAINT uk_takeoff_rules_type_measure UNIQUE (element_type_id, measure);

ALTER TABLE detected_elements ADD COLUMN element_type_id bigint REFERENCES element_types (id);
ALTER TABLE detected_elements ADD COLUMN type_proposed boolean NOT NULL DEFAULT false;
ALTER TABLE detected_elements ADD COLUMN type_reason varchar(300);

DELETE FROM element_work_items WHERE proposed;
ALTER TABLE element_work_items DROP COLUMN proposed;
ALTER TABLE element_work_items DROP COLUMN reason;
