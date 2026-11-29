ALTER TABLE complaints
    ADD COLUMN priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM';

ALTER TABLE complaints
    ADD COLUMN due_at DATETIME(6) NULL;

ALTER TABLE complaints
    ADD COLUMN sla_breached_notified BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE complaints
    ADD COLUMN resolution_photo_path VARCHAR(255) NULL;

CREATE INDEX idx_complaints_priority ON complaints (priority);
CREATE INDEX idx_complaints_due_at ON complaints (due_at);

CREATE TABLE complaint_comments (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    complaint_id BIGINT        NOT NULL,
    author_id    BIGINT        NOT NULL,
    body         VARCHAR(1000) NOT NULL,
    created_at   DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_comments_complaint FOREIGN KEY (complaint_id) REFERENCES complaints (id),
    CONSTRAINT fk_comments_author    FOREIGN KEY (author_id)    REFERENCES users (id)
) ENGINE = InnoDB;

CREATE INDEX idx_comments_complaint ON complaint_comments (complaint_id, created_at);
