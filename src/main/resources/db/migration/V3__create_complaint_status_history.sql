CREATE TABLE complaint_status_history (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    complaint_id    BIGINT      NOT NULL,
    previous_status VARCHAR(20) NULL,
    new_status      VARCHAR(20) NOT NULL,
    changed_by      BIGINT      NOT NULL,
    description     VARCHAR(600) NULL,
    changed_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_history_complaint FOREIGN KEY (complaint_id) REFERENCES complaints (id),
    CONSTRAINT fk_history_user      FOREIGN KEY (changed_by)   REFERENCES users (id)
) ENGINE = InnoDB;

CREATE INDEX idx_history_complaint ON complaint_status_history (complaint_id, changed_at);
