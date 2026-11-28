UPDATE validation_rules
SET alert_level = 'WARNING',
    description = description || ' (si arquitectura y estructuras cubren los mismos pisos)'
WHERE evaluated_field = 'ITEM_RATIO'
  AND measure = 'Tarrajeo'
  AND denominator_measure = 'Encofrado'
  AND applicable_element IN ('COLUMN', 'BEAM');
