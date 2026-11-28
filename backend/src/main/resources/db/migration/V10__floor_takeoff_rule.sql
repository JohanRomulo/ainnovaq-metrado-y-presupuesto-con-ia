ALTER TABLE takeoff_rules DROP CONSTRAINT ck_takeoff_rules_formula;
ALTER TABLE takeoff_rules ADD CONSTRAINT ck_takeoff_rules_formula CHECK (formula IN ('PLAN_AREA_X_HEIGHT', 'PLAN_AREA',
    'PERIMETER_X_HEIGHT', 'TWO_SIDES_LENGTH_X_HEIGHT', 'LENGTH_X_WIDTH_X_HEIGHT', 'BEAM_EXPOSED_SURFACE', 'WALL_AREA',
    'WALL_TWO_FACES', 'OPENING_AREA', 'LENGTH', 'COUNT', 'STEEL_BY_RATIO'));

INSERT INTO takeoff_rules (element_class, measure, formula, item_group_code, unit, default_catalog_code, sort_order) VALUES
    ('FLOOR', 'Piso terminado', 'PLAN_AREA', 'OE.3.4.2', 'M2', 'OE.3.4.2.54', 165);
