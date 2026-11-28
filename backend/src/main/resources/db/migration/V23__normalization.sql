CREATE TABLE detected_element_handles (
    detected_element_id bigint      NOT NULL REFERENCES detected_elements (id) ON DELETE CASCADE,
    handle              varchar(64) NOT NULL,
    PRIMARY KEY (detected_element_id, handle)
);
INSERT INTO detected_element_handles (detected_element_id, handle)
SELECT DISTINCT e.id, h
FROM detected_elements e, unnest(string_to_array(e.handles, ';')) AS h
WHERE h <> '';
ALTER TABLE detected_elements DROP COLUMN handles;

CREATE TABLE element_class_alternatives (
    detected_element_id bigint       NOT NULL REFERENCES detected_elements (id) ON DELETE CASCADE,
    position            int          NOT NULL,
    element_class       varchar(40)  NOT NULL,
    confidence          numeric(5,4) NOT NULL,
    PRIMARY KEY (detected_element_id, position),
    CONSTRAINT ck_element_class_alternatives_position CHECK (position >= 0),
    CONSTRAINT ck_element_class_alternatives_confidence CHECK (confidence BETWEEN 0 AND 1)
);
INSERT INTO element_class_alternatives (detected_element_id, position, element_class, confidence)
SELECT e.id, a.ord - 1, a.value ->> 'elementClass', round((a.value ->> 'confidence')::numeric, 4)
FROM detected_elements e,
     jsonb_array_elements(CASE WHEN jsonb_typeof(e.alternatives::jsonb) = 'array' THEN e.alternatives::jsonb
                               ELSE '[]'::jsonb END) WITH ORDINALITY AS a(value, ord)
WHERE e.alternatives IS NOT NULL AND e.alternatives <> '';
ALTER TABLE detected_elements DROP COLUMN alternatives;

ALTER TABLE budget_items DROP COLUMN subtotal;
ALTER TABLE budget_items DROP COLUMN applied_unit_cost;
ALTER TABLE budget_items ADD CONSTRAINT ck_budget_items_non_negative CHECK (quantity >= 0);
ALTER TABLE budgets DROP COLUMN direct_cost;
ALTER TABLE budgets DROP COLUMN overhead_amount;
ALTER TABLE budgets DROP COLUMN profit_amount;
ALTER TABLE budgets DROP COLUMN total;
ALTER TABLE budgets DROP COLUMN within_margin;
ALTER TABLE budgets DROP COLUMN vat_percentage;

CREATE VIEW budget_totals AS
WITH direct AS (
    SELECT b.id AS budget_id, coalesce(sum(round(i.quantity * uc.total_cost, 2)), 0) AS direct_cost
    FROM budgets b
    LEFT JOIN budget_chapters c ON c.budget_id = b.id
    LEFT JOIN budget_items i ON i.budget_chapter_id = c.id
    LEFT JOIN unit_costs uc ON uc.id = i.unit_cost_id
    GROUP BY b.id
),
amounts AS (
    SELECT d.budget_id, d.direct_cost,
           round(d.direct_cost * b.overhead_percentage / 100, 2) AS overhead_amount,
           round(d.direct_cost * b.profit_percentage / 100, 2) AS profit_amount,
           p.vat_percentage
    FROM direct d
    JOIN budgets b ON b.id = d.budget_id
    JOIN budget_parameters p ON p.id = b.budget_parameter_id
)
SELECT budget_id, direct_cost, overhead_amount, profit_amount,
       direct_cost + overhead_amount + profit_amount AS subtotal,
       round((direct_cost + overhead_amount + profit_amount) * vat_percentage / 100, 2) AS vat_amount,
       direct_cost + overhead_amount + profit_amount
           + round((direct_cost + overhead_amount + profit_amount) * vat_percentage / 100, 2) AS total
FROM amounts;

ALTER TABLE takeoffs DROP COLUMN status;

ALTER TABLE item_groups DROP COLUMN level;
ALTER TABLE budget_chapters DROP COLUMN level;

ALTER TABLE drawings ADD CONSTRAINT uk_drawings_drawing_set_file_hash UNIQUE (drawing_set_id, file_hash);
