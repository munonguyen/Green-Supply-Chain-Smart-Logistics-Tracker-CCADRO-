CREATE TABLE business_email_outbox (
 id uuid PRIMARY KEY,
 event_type varchar(64) NOT NULL,
 aggregate_reference varchar(120) NOT NULL,
 recipient_email varchar(255) NOT NULL,
 payload_json jsonb NOT NULL,
 status varchar(24) NOT NULL DEFAULT 'PENDING',
 attempts integer NOT NULL DEFAULT 0,
 next_attempt_at timestamptz NOT NULL DEFAULT now(),
 last_error varchar(500),
 created_at timestamptz NOT NULL DEFAULT now(),
 published_at timestamptz
);
CREATE INDEX business_email_outbox_pending ON business_email_outbox(next_attempt_at) WHERE status='PENDING';
CREATE TABLE business_email_inbox (
 id uuid PRIMARY KEY,
 event_type varchar(64) NOT NULL,
 aggregate_reference varchar(120) NOT NULL,
 recipient_email varchar(255) NOT NULL,
 payload_json jsonb NOT NULL,
 status varchar(24) NOT NULL DEFAULT 'PENDING',
 attempts integer NOT NULL DEFAULT 0,
 next_attempt_at timestamptz NOT NULL DEFAULT now(),
 processing_started_at timestamptz,
 provider_message_id varchar(255),
 last_error varchar(500),
 created_at timestamptz NOT NULL DEFAULT now(),
 sent_at timestamptz,
 CHECK(status IN ('PENDING','PROCESSING','SENT','FAILED','REVIEW_REQUIRED'))
);
CREATE INDEX business_email_inbox_pending ON business_email_inbox(next_attempt_at) WHERE status='PENDING';
CREATE TABLE business_email_retry_audit (
 id uuid PRIMARY KEY,
 email_id uuid NOT NULL REFERENCES business_email_inbox(id),
 actor varchar(120) NOT NULL,
 evidence_reference varchar(2000) NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now()
);

-- Earlier SENT callbacks represent provider acceptance. Correct their delivery label.
UPDATE payment_evidence SET delivery_status='PROVIDER_ACCEPTED',email_delivered_at=NULL
WHERE delivery_status='DELIVERED' AND email_provider_status='SENT';
