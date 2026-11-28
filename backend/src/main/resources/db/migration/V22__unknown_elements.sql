ALTER TABLE detected_elements DROP CONSTRAINT ck_detected_elements_review_status;
ALTER TABLE detected_elements ADD CONSTRAINT ck_detected_elements_review_status
    CHECK (review_status IN ('OK', 'REVIEW', 'DOUBTFUL', 'UNKNOWN'));
ALTER TABLE detected_elements ADD COLUMN unknown_group varchar(200);
