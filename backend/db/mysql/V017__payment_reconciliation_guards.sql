-- Serializes invoice issuance without changing or deleting historical invoices.
CREATE TABLE payment_invoice_slots (
 customer_id VARCHAR(100) NOT NULL,
 shipment_code VARCHAR(64) NOT NULL,
 PRIMARY KEY(customer_id,shipment_code)
) ENGINE=InnoDB;

ALTER TABLE payment_transactions
 ADD COLUMN refunded_at DATETIME(6) NULL,
 ADD COLUMN refund_reference VARCHAR(120) NULL,
 ADD COLUMN refunded_amount_vnd BIGINT NULL,
 ADD CONSTRAINT payment_refund_reference_unique UNIQUE(refund_reference),
 ADD CONSTRAINT payment_refunded_amount_check CHECK(refunded_amount_vnd IS NULL OR
   (refunded_amount_vnd > 0 AND refunded_amount_vnd = total_amount_vnd));

ALTER TABLE payos_orders
 ADD COLUMN provider_state VARCHAR(24) NOT NULL DEFAULT 'UNKNOWN',
 ADD COLUMN reconciliation_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
 ADD COLUMN amount_paid_vnd BIGINT NULL,
 ADD COLUMN provider_reference VARCHAR(120) NULL,
 ADD COLUMN last_checked_at DATETIME(6) NULL,
 ADD COLUMN next_check_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 ADD COLUMN check_claim_until DATETIME(6) NULL,
 ADD COLUMN reconciliation_note VARCHAR(200) NULL;
CREATE INDEX payos_reconciliation_due ON payos_orders(next_check_at,order_code);

-- One bank transfer cannot be manually reused to settle multiple invoices.
CREATE TABLE payment_manual_receipts (
 bank_reference VARCHAR(120) NOT NULL PRIMARY KEY,
 transaction_code VARCHAR(48) NOT NULL,
 amount_vnd BIGINT NOT NULL,
 recorded_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(transaction_code) REFERENCES payment_transactions(transaction_code),
 CHECK(amount_vnd>0)
) ENGINE=InnoDB;
