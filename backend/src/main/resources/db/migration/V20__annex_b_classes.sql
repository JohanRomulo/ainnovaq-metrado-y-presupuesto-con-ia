UPDATE takeoff_rules SET element_class = 'CLEANOUT_BOX' WHERE element_class = 'DRAIN_OR_CLEANOUT';
UPDATE detected_elements SET element_class = 'CLEANOUT_BOX' WHERE element_class = 'DRAIN_OR_CLEANOUT';
UPDATE detected_elements SET proposed_class = 'CLEANOUT_BOX' WHERE proposed_class = 'DRAIN_OR_CLEANOUT';
UPDATE detected_elements SET alternatives = replace(alternatives, 'DRAIN_OR_CLEANOUT', 'CLEANOUT_BOX')
WHERE alternatives LIKE '%DRAIN_OR_CLEANOUT%';
UPDATE height_suggestions SET element_class = 'CLEANOUT_BOX' WHERE element_class = 'DRAIN_OR_CLEANOUT';
UPDATE budget_suggestion_rules SET source_element_class = 'CLEANOUT_BOX'
WHERE source_element_class = 'DRAIN_OR_CLEANOUT';
UPDATE layer_block_mappings SET element_type = 'FLOOR_DRAIN' WHERE name IN ('SUMIDERO', 'SUMIDEROS');
UPDATE layer_block_mappings SET element_type = 'CLEANOUT_BOX' WHERE element_type = 'DRAIN_OR_CLEANOUT';

INSERT INTO takeoff_rules (element_class, measure, formula, item_group_code, unit, default_catalog_code, sort_order)
VALUES
    ('FOUNDATION_BEAM', 'Concreto', 'LENGTH_X_WIDTH_X_HEIGHT', 'OE.2.3.3', 'M3', 'OE.2.3.3.36', 102),
    ('FOUNDATION_BEAM', 'Encofrado', 'TWO_SIDES_LENGTH_X_HEIGHT', 'OE.2.3.3', 'M2', 'OE.2.3.3.81', 104),
    ('PLINTH', 'Concreto', 'LENGTH_X_WIDTH_X_HEIGHT', 'OE.2.2.6', 'M3', 'OE.2.2.6.11', 106),
    ('SLAB', 'Concreto', 'PLAN_AREA_X_HEIGHT', 'OE.2.3.9.2', 'M3', 'OE.2.3.9.2.36', 125),
    ('RAILING', 'Baranda', 'LENGTH', 'OE.3.7.10', 'M', 'OE.3.7.10.11', 165),
    ('BIDET', 'Aparato sanitario', 'COUNT', 'OE.4.1.1', 'PZA', NULL, 252),
    ('BIDET', 'Salida de desagüe', 'COUNT', 'OE.4.6.1', 'PTO', 'OE.4.6.1.11', 253),
    ('BIDET', 'Salida de agua fría', 'COUNT', 'OE.4.2.1', 'PTO', 'OE.4.2.1.11', 254),
    ('KITCHEN_SINK', 'Aparato sanitario', 'COUNT', 'OE.4.1.1', 'PZA', NULL, 272),
    ('KITCHEN_SINK', 'Salida de desagüe', 'COUNT', 'OE.4.6.1', 'PTO', 'OE.4.6.1.11', 273),
    ('KITCHEN_SINK', 'Salida de agua fría', 'COUNT', 'OE.4.2.1', 'PTO', 'OE.4.2.1.11', 274),
    ('URINAL', 'Aparato sanitario', 'COUNT', 'OE.4.1.1', 'PZA', 'OE.4.1.1.71', 282),
    ('URINAL', 'Salida de desagüe', 'COUNT', 'OE.4.6.1', 'PTO', 'OE.4.6.1.11', 283),
    ('URINAL', 'Salida de agua fría', 'COUNT', 'OE.4.2.1', 'PTO', 'OE.4.2.1.11', 284),
    ('FLOOR_DRAIN', 'Sumidero', 'COUNT', 'OE.4.6.4', 'PZA', NULL, 286),
    ('THREADED_CLEANOUT', 'Registro roscado', 'COUNT', 'OE.4.6.4', 'PZA', NULL, 288),
    ('VALVE', 'Válvula', 'COUNT', 'OE.4.2.5', 'PZA', 'OE.4.2.5.11', 292),
    ('WATER_HEATER', 'Terma', 'COUNT', 'OE.4.2.7', 'PZA', NULL, 294),
    ('VENT_PIPE', 'Salida de ventilación', 'COUNT', 'OE.4.6.1', 'PTO', 'OE.4.6.1.13', 325),
    ('SPECIAL_OUTLET', 'Salida de fuerza', 'COUNT', 'OE.5.2.1', 'PTO', 'OE.5.2.1.81', 175),
    ('COMMUNICATIONS', 'Salida de comunicaciones', 'COUNT', 'OE.5.2.1', 'PTO', NULL, 195),
    ('DOORBELL', 'Salida de timbre', 'COUNT', 'OE.5.2.1', 'PTO', 'OE.5.2.1.95', 197),
    ('GROUNDING', 'Pozo a tierra', 'COUNT', 'OE.5.2.8', 'PZA', NULL, 205);
