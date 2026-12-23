CREATE TABLE IF NOT EXISTS payment_instruction (
    payment_id        VARCHAR(64) PRIMARY KEY,
    end_to_end_id     VARCHAR(64) NOT NULL UNIQUE,
    debtor_iban       VARCHAR(34) NOT NULL,
    creditor_iban     VARCHAR(34) NOT NULL,
    instructed_amount DECIMAL(18, 4) NOT NULL,
    currency          VARCHAR(3) NOT NULL,
    status            VARCHAR(32) NOT NULL,
    pacs008_xml       LONGTEXT,
    pacs002_status    VARCHAR(16),
    created_at        TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at        TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS idempotency_record (
    idempotency_key   VARCHAR(64) PRIMARY KEY,
    payment_id        VARCHAR(64) NOT NULL,
    created_at        TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS payment_outbox (
    id                CHAR(36) PRIMARY KEY,
    aggregate_type    VARCHAR(32) NOT NULL,
    aggregate_id      VARCHAR(64) NOT NULL,
    event_type        VARCHAR(64) NOT NULL,
    payload           LONGTEXT NOT NULL,
    created_at        TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;