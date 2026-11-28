ALTER TABLE element_work_items ADD COLUMN proposed boolean NOT NULL DEFAULT false;
ALTER TABLE element_work_items ADD COLUMN reason varchar(300);
