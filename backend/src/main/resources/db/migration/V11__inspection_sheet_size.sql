ALTER TABLE drawing_inspections ADD COLUMN sheet_count int NOT NULL DEFAULT 1;
ALTER TABLE drawing_inspections ADD COLUMN sheet_width double precision;
ALTER TABLE drawing_inspections ADD COLUMN sheet_height double precision;
