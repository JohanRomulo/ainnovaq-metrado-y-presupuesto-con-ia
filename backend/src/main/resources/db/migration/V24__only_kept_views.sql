ALTER TABLE processing_jobs ADD COLUMN only_kept_views boolean NOT NULL DEFAULT false;
ALTER TABLE processing_jobs ADD COLUMN left_out_candidates int NOT NULL DEFAULT 0;

CREATE TABLE drawing_inspection_disciplines (
    drawing_id bigint      NOT NULL REFERENCES drawing_inspections (drawing_id) ON DELETE CASCADE,
    discipline varchar(20) NOT NULL,
    PRIMARY KEY (drawing_id, discipline)
);
