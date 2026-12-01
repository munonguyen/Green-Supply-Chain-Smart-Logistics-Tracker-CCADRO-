ALTER TABLE contract_review ADD COLUMN verification_method varchar(48);
UPDATE contract_review SET verification_method='MANUAL_INDEPENDENT_REVIEW' WHERE status='APPROVED';
ALTER TABLE contract_review ADD CONSTRAINT contract_review_verification_method
 CHECK (verification_method IS NULL OR verification_method='MANUAL_INDEPENDENT_REVIEW');
