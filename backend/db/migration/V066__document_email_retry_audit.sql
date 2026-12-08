CREATE TABLE document_email_retry_audit (
 id uuid PRIMARY KEY,
 email_kind varchar(16) NOT NULL CHECK(email_kind IN ('CONTRACT','PAYMENT')),
 email_id uuid NOT NULL,
 actor varchar(120) NOT NULL,
 evidence_reference varchar(2000) NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX document_email_retry_history ON document_email_retry_audit(email_kind,email_id,created_at);
