-- Claims are committed before network I/O. A token fences late workers after lease recovery.
ALTER TABLE outbox_event
 ADD COLUMN next_attempt_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 ADD COLUMN claim_token CHAR(36) NULL,
 ADD COLUMN claimed_at DATETIME(6) NULL,
 ADD COLUMN last_error VARCHAR(500) NULL;
ALTER TABLE contract_mail_outbox ADD COLUMN claim_token CHAR(36) NULL, ADD COLUMN claimed_at DATETIME(6) NULL;
ALTER TABLE business_email_outbox ADD COLUMN claim_token CHAR(36) NULL, ADD COLUMN claimed_at DATETIME(6) NULL;
CREATE INDEX outbox_relay_ready ON outbox_event(aggregate_type,status,next_attempt_at,created_at,id);
CREATE INDEX contract_relay_ready ON contract_mail_outbox(status,next_attempt_at,created_at,id);
CREATE INDEX business_relay_ready ON business_email_outbox(status,next_attempt_at,created_at,id);
DROP INDEX idx_outbox_payment_pending ON outbox_event;

ALTER TABLE payment_email_inbox
 ADD COLUMN callback_claim_token CHAR(36) NULL,
 ADD COLUMN callback_claimed_at DATETIME(6) NULL,
 ADD COLUMN callback_next_attempt_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);
CREATE INDEX payment_callback_ready ON payment_email_inbox(status_callback_pending,callback_next_attempt_at,created_at,event_id);

-- Inserting the inbox key and notification is one DB transaction. Duplicates wait for it.
CREATE TABLE notification_event_inbox (
 event_id CHAR(36) NOT NULL PRIMARY KEY,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
ALTER TABLE emergency_notification ADD COLUMN event_id CHAR(36) NULL;
CREATE UNIQUE INDEX notification_source_event ON emergency_notification(event_id);

CREATE TABLE relay_retry_audit (
 id CHAR(36) NOT NULL PRIMARY KEY,
 event_id CHAR(36) NOT NULL,
 queue_name VARCHAR(40) NOT NULL,
 actor VARCHAR(100) NOT NULL,
 reason VARCHAR(500) NOT NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
