INSERT INTO layer_block_mappings (name, element_type, applies_to) VALUES
    ('DETALLE', 'OTHER', 'LAYER'),
    ('DETALLES', 'OTHER', 'LAYER'),
    ('TEXTURA', 'OTHER', 'LAYER'),
    ('TEXTURAS', 'OTHER', 'LAYER')
ON CONFLICT DO NOTHING;
