ALTER TABLE processing_jobs DROP CONSTRAINT ck_processing_jobs_status;
ALTER TABLE processing_jobs ADD CONSTRAINT ck_processing_jobs_status
    CHECK (status IN ('RUNNING', 'DONE', 'FAILED', 'CANCELLED'));
ALTER TABLE processing_jobs ADD COLUMN error_code varchar(40);

ALTER TABLE drawing_inspections
    ADD COLUMN entity_count    integer,
    ADD COLUMN detected_unit   varchar(10),
    ADD COLUMN unit_source     varchar(20),
    ADD COLUMN suggested_scale varchar(20),
    ADD COLUMN width_m         double precision,
    ADD COLUMN height_m        double precision;
