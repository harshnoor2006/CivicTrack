CREATE TABLE complaints (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    complaint_code VARCHAR(20)  NOT NULL,
    title          VARCHAR(150) NOT NULL,
    description    TEXT         NOT NULL,
    category       VARCHAR(40)  NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    location       VARCHAR(255) NOT NULL,
    photo_path     VARCHAR(255) NULL,
    citizen_id     BIGINT       NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_complaints_code UNIQUE (complaint_code),
    CONSTRAINT fk_complaints_citizen FOREIGN KEY (citizen_id) REFERENCES users (id)
) ENGINE = InnoDB;

CREATE INDEX idx_complaints_status  ON complaints (status);
CREATE INDEX idx_complaints_citizen ON complaints (citizen_id);
