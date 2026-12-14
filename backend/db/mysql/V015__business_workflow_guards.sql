-- New invoices identify the exact MSA that owns their credit reservation.
-- Legacy references remain NULL: do not guess an MSA from its current status or date.
ALTER TABLE payment_transactions ADD COLUMN credit_contract_id CHAR(36) NULL;
ALTER TABLE payment_transactions ADD CONSTRAINT payment_credit_contract_fk
 FOREIGN KEY (credit_contract_id) REFERENCES b2b_contracts(id);
CREATE INDEX payment_credit_contract ON payment_transactions(credit_contract_id,payment_status,is_deleted);

-- Fence a late dispatch worker after explicit recovery of an interrupted operation.
ALTER TABLE saga_state_log ADD COLUMN claim_token CHAR(36) NULL,
 ADD COLUMN claim_expires_at DATETIME(6) NULL;
CREATE TABLE dispatch_recovery_audit (
 id CHAR(36) NOT NULL PRIMARY KEY,
 saga_id CHAR(36) NOT NULL,
 dispatch_code VARCHAR(50) NOT NULL,
 actor VARCHAR(100) NOT NULL,
 reason VARCHAR(500) NOT NULL,
 observed_trip_id CHAR(36) NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(saga_id) REFERENCES saga_state_log(id)
) ENGINE=InnoDB;
