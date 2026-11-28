ALTER TABLE drawing_views ADD COLUMN view_role varchar(20) NOT NULL DEFAULT 'OTHER';
ALTER TABLE drawing_views ADD COLUMN discipline varchar(20);

UPDATE drawing_views SET view_role = CASE
    WHEN view_type LIKE '%\_PLAN' THEN 'PLAN'
    ELSE view_type
END;
UPDATE drawing_views v SET discipline = d.discipline
FROM (SELECT v2.id, CASE v2.view_type
        WHEN 'ARCHITECTURE_PLAN' THEN 'ARCHITECTURE'
        WHEN 'STRUCTURAL_PLAN' THEN 'STRUCTURES'
        WHEN 'FOUNDATION_PLAN' THEN 'STRUCTURES'
        WHEN 'ELECTRICAL_PLAN' THEN 'ELECTRICAL'
        WHEN 'PLUMBING_PLAN' THEN 'PLUMBING'
    END AS discipline, s.discipline AS sheet_discipline
    FROM drawing_views v2 JOIN sheets s ON s.id = v2.sheet_id) d
WHERE v.id = d.id AND d.discipline IS NOT NULL AND d.discipline IS DISTINCT FROM d.sheet_discipline;

ALTER TABLE drawing_views DROP CONSTRAINT ck_drawing_views_view_type;
ALTER TABLE drawing_views DROP COLUMN view_type;
ALTER TABLE drawing_views ADD CONSTRAINT ck_drawing_views_view_role
    CHECK (view_role IN ('PLAN', 'SECTION', 'ELEVATION', 'DETAIL', 'SCHEDULE_LEGEND', 'OTHER'));
ALTER TABLE drawing_views ADD CONSTRAINT ck_drawing_views_discipline
    CHECK (discipline IN ('ARCHITECTURE', 'STRUCTURES', 'ELECTRICAL', 'PLUMBING'));
