ALTER TABLE b2b_contracts ADD COLUMN version bigint NOT NULL DEFAULT 0;
CREATE TABLE contract_review (
 contract_number varchar(48) PRIMARY KEY REFERENCES b2b_contracts(contract_number),
 status varchar(32) NOT NULL DEFAULT 'INVITED',
 invited_by varchar(120) NOT NULL,
 recipient_email varchar(255) NOT NULL,
 document_snapshot text NOT NULL,
 issued_pdf bytea,
 document_sha256 varchar(64) NOT NULL,
 submitted_by varchar(120),
 representative_name varchar(200),
 authority_reference varchar(500),
 signed_pdf bytea,
 signed_pdf_sha256 varchar(64),
 authority_pdf bytea,
 submitted_at timestamptz,
 reviewed_by varchar(120),
 reviewed_at timestamptz,
 review_evidence varchar(2000),
 rejection_reason varchar(2000),
 CHECK (status IN ('INVITED','PENDING_REVIEW','APPROVED','REJECTED'))
);
CREATE SEQUENCE payos_order_code_seq START WITH 100000;
CREATE TABLE payos_orders (
 order_code bigint PRIMARY KEY DEFAULT nextval('payos_order_code_seq'),
 transaction_code varchar(48) UNIQUE NOT NULL REFERENCES payment_transactions(transaction_code),
 shipment_code varchar(64) NOT NULL,
 customer_id varchar(100) NOT NULL,
 UNIQUE(customer_id,shipment_code),
 amount_vnd bigint NOT NULL CHECK(amount_vnd > 0),
 payment_link_id varchar(100),
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE contract_mail_outbox (
 id uuid PRIMARY KEY,
 contract_number varchar(48) NOT NULL REFERENCES b2b_contracts(contract_number),
 recipient_email varchar(255) NOT NULL,
 document_snapshot text NOT NULL,
 status varchar(32) NOT NULL DEFAULT 'PENDING',
 attempts integer NOT NULL DEFAULT 0,
 next_attempt_at timestamptz NOT NULL DEFAULT now(),
 created_at timestamptz NOT NULL DEFAULT now(),
 last_error varchar(500)
);
CREATE INDEX contract_mail_pending ON contract_mail_outbox(next_attempt_at) WHERE status='PENDING';
CREATE TABLE contract_mail_inbox (
 id uuid PRIMARY KEY,
 payload_json jsonb NOT NULL,
 status varchar(32) NOT NULL DEFAULT 'PENDING',
 attempts integer NOT NULL DEFAULT 0,
 next_attempt_at timestamptz NOT NULL DEFAULT now(),
 created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE contract_review_history (
 id uuid PRIMARY KEY,
 contract_number varchar(48) NOT NULL REFERENCES b2b_contracts(contract_number),
 event_type varchar(32) NOT NULL,
 actor varchar(120) NOT NULL,
 metadata jsonb NOT NULL,
 signed_pdf bytea,
 authority_pdf bytea,
 occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX contract_review_history_timeline ON contract_review_history(contract_number,occurred_at);
