INSERT INTO element_types (code, element_class, name, is_default, sort_order) VALUES
    ('ROOF_COVER_LIGHT',            'ROOF_COVER', 'Cobertura liviana (policarbonato, fibrocemento, teja)', true,  1),
    ('ROOF_COVER_PASTELERO_MORTAR', 'ROOF_COVER', 'Ladrillo pastelero sobre mortero',                    false, 2),
    ('ROOF_COVER_PASTELERO_MUD',    'ROOF_COVER', 'Ladrillo pastelero sobre torta de barro',             false, 3),
    ('ROOF_COVER_MUD',              'ROOF_COVER', 'Torta de barro',                                      false, 4);

INSERT INTO takeoff_rules (element_type_id, measure, formula, item_group_code, unit, default_catalog_code, sort_order)
SELECT t.id, 'Cobertura', 'PLAN_AREA', 'OE.3.6', 'M2',
       CASE t.code
           WHEN 'ROOF_COVER_PASTELERO_MORTAR' THEN 'OE.3.6.3.11'
           WHEN 'ROOF_COVER_PASTELERO_MUD' THEN 'OE.3.6.2.11'
           WHEN 'ROOF_COVER_MUD' THEN 'OE.3.6.1.11'
       END,
       166
FROM element_types t
WHERE t.element_class = 'ROOF_COVER';
