INSERT INTO validation_rules (description, evaluated_field, operator, min_value, max_value, expected_unit,
                              applicable_element, applicable_project_type, alert_level, standard_reference) VALUES
    ('Esbeltez máxima del muro portante (altura / espesor; zonas sísmicas 2 y 3)', 'ELEMENT_HEIGHT_TO_THICKNESS',
     'LESS_OR_EQUAL', NULL, 20, NULL, 'WALL', NULL, 'WARNING', 'E.070 art. 19.1 a)'),
    ('Esbeltez máxima de la placa (altura / espesor)', 'ELEMENT_HEIGHT_TO_THICKNESS', 'LESS_OR_EQUAL',
     NULL, 25, NULL, 'SHEAR_WALL', NULL, 'WARNING', 'E.060 21.9.3.2');
