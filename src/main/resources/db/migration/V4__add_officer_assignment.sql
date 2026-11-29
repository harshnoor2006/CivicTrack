ALTER TABLE complaints
    ADD COLUMN assigned_officer_id BIGINT NULL;

ALTER TABLE complaints
    ADD CONSTRAINT fk_complaints_assigned_officer
        FOREIGN KEY (assigned_officer_id) REFERENCES users (id);

CREATE INDEX idx_complaints_officer ON complaints (assigned_officer_id);
