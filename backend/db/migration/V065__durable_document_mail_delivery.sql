ALTER TABLE contract_mail_inbox ADD COLUMN processing_started_at timestamptz;
ALTER TABLE contract_mail_inbox ADD COLUMN last_error varchar(500);
ALTER TABLE contract_mail_inbox ADD COLUMN provider_message_id varchar(255);
ALTER TABLE contract_mail_inbox ADD COLUMN sent_at timestamptz;
ALTER TABLE payment_email_inbox ADD COLUMN processing_started_at timestamptz;
ALTER TABLE payment_email_inbox ADD COLUMN status_callback_pending boolean NOT NULL DEFAULT false;
UPDATE payment_email_inbox SET status_callback_pending=true
 WHERE status IN ('PROVIDER_ACCEPTED','REVIEW_REQUIRED','FAILED');
CREATE INDEX payment_email_callback_pending ON payment_email_inbox(created_at)
 WHERE status_callback_pending;
