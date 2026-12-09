-- Attempts live independently of the financial transaction; committed edges share its transaction.
CREATE TABLE financial_operation_attempt (
 id uuid PRIMARY KEY, service_name varchar(80) NOT NULL, operation varchar(60) NOT NULL,
 reference varchar(100), trace_id varchar(32), span_id varchar(16),
 from_state varchar(40), to_state varchar(40), outcome varchar(30) NOT NULL DEFAULT 'STARTED',
 error_type varchar(160), started_at timestamptz NOT NULL DEFAULT now(), completed_at timestamptz,
 duration_ms double precision, CHECK(outcome IN('STARTED','COMMITTED','ROLLED_BACK','REJECTED','DUPLICATE','COMPLETED','UNKNOWN'))
);
CREATE INDEX ix_financial_attempt_time ON financial_operation_attempt(started_at DESC,id DESC);
CREATE INDEX ix_financial_attempt_trace ON financial_operation_attempt(trace_id,started_at,id);
CREATE INDEX ix_financial_attempt_reference ON financial_operation_attempt(reference,started_at DESC,id DESC);
CREATE TABLE financial_transition (
 id uuid PRIMARY KEY,attempt_id uuid NOT NULL,reference varchar(100) NOT NULL,
 operation varchar(60) NOT NULL,from_state varchar(40) NOT NULL,to_state varchar(40) NOT NULL,
 trace_id varchar(32),created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(attempt_id,reference,from_state,to_state)
);
CREATE INDEX ix_financial_transition_time ON financial_transition(created_at,operation,from_state,to_state);
CREATE INDEX ix_financial_transition_attempt ON financial_transition(attempt_id);
CREATE TABLE financial_dead_letter (
 id uuid PRIMARY KEY,source_service varchar(80) NOT NULL,topic varchar(200) NOT NULL,
 partition_id integer NOT NULL,record_offset bigint NOT NULL,trace_id varchar(32),
 error_type varchar(160) NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(source_service,topic,partition_id,record_offset)
);
ALTER TABLE contract_mail_outbox ADD COLUMN traceparent varchar(55);
ALTER TABLE business_email_outbox ADD COLUMN traceparent varchar(55);
ALTER TABLE payment_email_inbox ADD COLUMN traceparent varchar(55);
ALTER TABLE contract_mail_inbox ADD COLUMN traceparent varchar(55);
ALTER TABLE payment_email_inbox ADD COLUMN status_version bigint NOT NULL DEFAULT 0;
ALTER TABLE payment_evidence ADD COLUMN email_status_version bigint NOT NULL DEFAULT 0;
CREATE FUNCTION increment_payment_email_status_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 NEW.status_version := OLD.status_version + CASE WHEN NEW.status IS DISTINCT FROM OLD.status THEN 1 ELSE 0 END;
 RETURN NEW;
END $$;
CREATE TRIGGER tr_payment_email_status_version BEFORE UPDATE ON payment_email_inbox
FOR EACH ROW EXECUTE FUNCTION increment_payment_email_status_version();
