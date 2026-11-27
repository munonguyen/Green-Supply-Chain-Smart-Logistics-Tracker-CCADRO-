CREATE TABLE company_applications (
 id uuid PRIMARY KEY,
 applicant_username varchar(120) NOT NULL UNIQUE REFERENCES users(username),
 status varchar(24) NOT NULL DEFAULT 'PENDING_REVIEW',
 profile_json jsonb NOT NULL,
 registration_pdf bytea NOT NULL,
 authority_pdf bytea NOT NULL,
 submitted_at timestamptz NOT NULL DEFAULT now(),
 reviewed_by varchar(120),
 reviewed_at timestamptz,
 review_reference varchar(2000),
 rejection_reason varchar(2000),
 company_id uuid REFERENCES companies(id),
 CHECK(status IN ('PENDING_REVIEW','APPROVED','REJECTED'))
);
CREATE TABLE company_application_history (
 id uuid PRIMARY KEY,
 application_id uuid NOT NULL REFERENCES company_applications(id),
 actor varchar(120) NOT NULL,
 event_type varchar(24) NOT NULL,
 review_reference varchar(2000),
 rejection_reason varchar(2000),
 profile_json jsonb NOT NULL,
 registration_pdf bytea NOT NULL,
 authority_pdf bytea NOT NULL,
 recorded_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE contract_review ADD COLUMN document_text_check varchar(32);
ALTER TABLE contract_review ADD COLUMN digital_signature_present boolean;
ALTER TABLE contract_review ADD COLUMN submitted_document_sha256 varchar(64);

CREATE INDEX company_applications_pending ON company_applications(submitted_at) WHERE status='PENDING_REVIEW';
CREATE INDEX company_application_history_timeline ON company_application_history(application_id,recorded_at);
