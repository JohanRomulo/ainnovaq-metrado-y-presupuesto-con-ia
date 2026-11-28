CREATE TABLE height_suggestions (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drawing_id    bigint        NOT NULL REFERENCES drawings (id) ON DELETE CASCADE,
    element_class varchar(40)   NOT NULL,
    parameter     varchar(10)   NOT NULL,
    value         numeric(8,3)  NOT NULL,
    floor_level   varchar(50),
    sheet_code    varchar(30),
    view_title    varchar(255),
    evidence      text,
    CONSTRAINT ck_height_suggestions_parameter CHECK (parameter IN ('HEIGHT', 'THICKNESS'))
);
CREATE INDEX ix_height_suggestions_drawing ON height_suggestions (drawing_id);
