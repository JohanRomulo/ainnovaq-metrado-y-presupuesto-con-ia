ALTER TABLE drawing_views ADD COLUMN installation_system varchar(20)
    CHECK (installation_system IN ('WATER', 'DRAINAGE', 'LIGHTING', 'OUTLETS', 'COMMUNICATIONS', 'GAS'));
