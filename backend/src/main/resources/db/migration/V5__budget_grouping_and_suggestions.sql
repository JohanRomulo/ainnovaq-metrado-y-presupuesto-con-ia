ALTER TABLE takeoff_rules ADD COLUMN ratio numeric(10,2);
ALTER TABLE takeoff_rules ADD COLUMN chapter_code varchar(30);
ALTER TABLE takeoff_rules DROP CONSTRAINT ck_takeoff_rules_formula;
ALTER TABLE takeoff_rules ADD CONSTRAINT ck_takeoff_rules_formula CHECK (formula IN ('PLAN_AREA_X_HEIGHT',
    'PERIMETER_X_HEIGHT', 'TWO_SIDES_LENGTH_X_HEIGHT', 'LENGTH_X_WIDTH_X_HEIGHT', 'BEAM_EXPOSED_SURFACE', 'WALL_AREA',
    'WALL_TWO_FACES', 'OPENING_AREA', 'LENGTH', 'COUNT', 'STEEL_BY_RATIO'));
ALTER TABLE takeoff_rules ADD CONSTRAINT ck_takeoff_rules_ratio
    CHECK (formula <> 'STEEL_BY_RATIO' OR (ratio IS NOT NULL AND ratio > 0));

INSERT INTO takeoff_rules (element_class, measure, formula, item_group_code, unit, default_catalog_code, ratio,
                           chapter_code, sort_order) VALUES
    ('COLUMN', 'Acero', 'STEEL_BY_RATIO', 'OE.2.3.81', 'KG', 'OE.2.3.81.01', 145, 'OE.2.3.7', 330),
    ('BEAM', 'Acero', 'STEEL_BY_RATIO', 'OE.2.3.81', 'KG', 'OE.2.3.81.01', 220, 'OE.2.3.8', 340),
    ('FOOTING', 'Acero', 'STEEL_BY_RATIO', 'OE.2.3.81', 'KG', 'OE.2.3.81.01', 20, 'OE.2.3.2', 350),
    ('STRIP_FOUNDATION', 'Acero', 'STEEL_BY_RATIO', 'OE.2.3.81', 'KG', 'OE.2.3.81.01', 80, 'OE.2.3.1', 360),
    ('SHEAR_WALL', 'Acero', 'STEEL_BY_RATIO', 'OE.2.3.81', 'KG', 'OE.2.3.81.01', 100, 'OE.2.3.6', 370),
    ('RETAINING_WALL', 'Acero', 'STEEL_BY_RATIO', 'OE.2.3.81', 'KG', 'OE.2.3.81.01', 90, 'OE.2.3.6', 380);

ALTER TABLE budget_parameters ADD COLUMN min_profit_percentage numeric(5,2) NOT NULL DEFAULT 5.00;
ALTER TABLE budget_parameters ADD CONSTRAINT ck_budget_parameters_min_profit
    CHECK (min_profit_percentage BETWEEN 0 AND 100);

ALTER TABLE budgets ADD COLUMN overhead_percentage numeric(5,2) NOT NULL;
ALTER TABLE budgets ADD COLUMN profit_percentage numeric(5,2) NOT NULL;
ALTER TABLE budgets ADD COLUMN vat_percentage numeric(5,2) NOT NULL;
ALTER TABLE budgets ADD CONSTRAINT ck_budgets_percentages CHECK (overhead_percentage BETWEEN 0 AND 100
    AND profit_percentage BETWEEN 0 AND 100 AND vat_percentage BETWEEN 0 AND 100);

CREATE TABLE budget_suggestion_rules (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    description          varchar(150)  NOT NULL,
    source               varchar(20)   NOT NULL,
    source_element_class varchar(40),
    source_measure       varchar(100),
    factor               numeric(10,4) NOT NULL DEFAULT 1,
    chapter_code         varchar(30)   NOT NULL,
    unit                 varchar(20)   NOT NULL,
    default_catalog_code varchar(30),
    sort_order           int           NOT NULL DEFAULT 0,
    active               boolean       NOT NULL DEFAULT true,
    CONSTRAINT ck_budget_suggestion_rules_source CHECK (source IN ('FOOTPRINT_AREA', 'BUILT_AREA',
        'FOUNDATION_VOLUME', 'FOOTING_PLAN_AREA', 'OPENING_PERIMETER', 'TAKEOFF_RULE', 'MANUAL')),
    CONSTRAINT ck_budget_suggestion_rules_takeoff_rule CHECK (source <> 'TAKEOFF_RULE'
        OR (source_element_class IS NOT NULL AND source_measure IS NOT NULL)),
    CONSTRAINT ck_budget_suggestion_rules_factor CHECK (factor > 0)
);

ALTER TABLE budget_items DROP COLUMN takeoff_item_id;
ALTER TABLE budget_items ADD COLUMN origin varchar(10) NOT NULL;
ALTER TABLE budget_items ADD COLUMN budget_suggestion_rule_id bigint REFERENCES budget_suggestion_rules (id);
ALTER TABLE budget_items ADD COLUMN sort_order int NOT NULL DEFAULT 0;
ALTER TABLE budget_items ADD CONSTRAINT ck_budget_items_origin CHECK (origin IN ('TAKEOFF', 'SUGGESTED', 'MANUAL'));
CREATE INDEX ix_budget_items_suggestion_rule ON budget_items (budget_suggestion_rule_id);

CREATE TABLE budget_item_takeoff_items (
    budget_item_id  bigint NOT NULL REFERENCES budget_items (id) ON DELETE CASCADE,
    takeoff_item_id bigint NOT NULL REFERENCES takeoff_items (id),
    PRIMARY KEY (budget_item_id, takeoff_item_id),
    CONSTRAINT uk_budget_item_takeoff_items_takeoff_item UNIQUE (takeoff_item_id)
);

CREATE TABLE budget_exclusions (
    id                        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    budget_id                 bigint      NOT NULL REFERENCES budgets (id) ON DELETE CASCADE,
    takeoff_item_id           bigint REFERENCES takeoff_items (id),
    budget_suggestion_rule_id bigint REFERENCES budget_suggestion_rules (id),
    reason                    text        NOT NULL,
    excluded_at               timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_budget_exclusions_target CHECK ((takeoff_item_id IS NULL) <> (budget_suggestion_rule_id IS NULL)),
    CONSTRAINT ck_budget_exclusions_reason CHECK (length(trim(reason)) > 0),
    CONSTRAINT uk_budget_exclusions_takeoff_item UNIQUE (budget_id, takeoff_item_id),
    CONSTRAINT uk_budget_exclusions_suggestion UNIQUE (budget_id, budget_suggestion_rule_id)
);
CREATE INDEX ix_budget_exclusions_takeoff_item ON budget_exclusions (takeoff_item_id);
CREATE INDEX ix_budget_exclusions_suggestion_rule ON budget_exclusions (budget_suggestion_rule_id);

INSERT INTO budget_suggestion_rules (description, source, source_element_class, source_measure, factor, chapter_code,
                                     unit, default_catalog_code, sort_order) VALUES
    ('Limpieza del terreno', 'FOOTPRINT_AREA', NULL, NULL, 1, 'OE.1', 'M2', NULL, 10),
    ('Trazo, niveles y replanteo', 'FOOTPRINT_AREA', NULL, NULL, 1, 'OE.1', 'M2', NULL, 20),
    ('Nivelación interior y apisonado', 'FOOTPRINT_AREA', NULL, NULL, 1, 'OE.2.1', 'M2', NULL, 30),
    ('Excavación para cimientos', 'FOUNDATION_VOLUME', NULL, NULL, 1, 'OE.2.1', 'M3', NULL, 40),
    ('Eliminación de material excedente', 'FOUNDATION_VOLUME', NULL, NULL, 1.25, 'OE.2.1', 'M3', NULL, 50),
    ('Solado', 'FOOTING_PLAN_AREA', NULL, NULL, 1, 'OE.2.2.3', 'M2', 'OE.2.2.3.11', 60),
    ('Falso piso', 'FOOTPRINT_AREA', NULL, NULL, 1, 'OE.2.2.9', 'M2', 'OE.2.2.9.21', 70),
    ('Vestidura de derrames', 'OPENING_PERIMETER', NULL, NULL, 1, 'OE.3.2.11', 'M', 'OE.3.2.11.11', 80),
    ('Cielorraso', 'BUILT_AREA', NULL, NULL, 1, 'OE.3.3.3', 'M2', 'OE.3.3.3.11', 90),
    ('Contrapiso', 'BUILT_AREA', NULL, NULL, 1, 'OE.3.4.1', 'M2', 'OE.3.4.1.11', 100),
    ('Pintura de muros interiores', 'TAKEOFF_RULE', 'WALL', 'Tarrajeo', 1, 'OE.3.11.1', 'M2', 'OE.3.11.1.13', 110),
    ('Pintura de cielorrasos', 'BUILT_AREA', NULL, NULL, 1, 'OE.3.11.1', 'M2', 'OE.3.11.1.32', 120),
    ('Limpieza final de obra', 'MANUAL', NULL, NULL, 1, 'OE.3.12', 'GLB', NULL, 130);
