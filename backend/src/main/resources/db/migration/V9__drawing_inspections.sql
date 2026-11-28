CREATE TABLE drawing_inspections (
    drawing_id     bigint       PRIMARY KEY REFERENCES drawings (id) ON DELETE CASCADE,
    dxf_version    varchar(10)  NOT NULL,
    declared_unit  varchar(5),
    estimated_unit varchar(5)   NOT NULL,
    extent_width   double precision NOT NULL,
    extent_height  double precision NOT NULL,
    inspected_at   timestamptz  NOT NULL DEFAULT now()
);
