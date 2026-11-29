CREATE TABLE notifications (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    recipient_id BIGINT       NOT NULL,
    complaint_id BIGINT       NULL,
    title        VARCHAR(150) NOT NULL,
    message      VARCHAR(600) NOT NULL,
    is_read      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_id) REFERENCES users (id),
    CONSTRAINT fk_notifications_complaint FOREIGN KEY (complaint_id) REFERENCES complaints (id)
) ENGINE = InnoDB;

CREATE INDEX idx_notifications_recipient_read ON notifications (recipient_id, is_read, created_at);
