-- A provider receipt may settle one invoice only. Failed attempts never reserve a receipt.
CREATE TABLE payment_gateway_receipts (
  provider VARCHAR(20) NOT NULL,
  provider_reference VARCHAR(120) NOT NULL,
  transaction_code VARCHAR(48) NOT NULL,
  amount_vnd BIGINT NOT NULL,
  received_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY(provider,provider_reference),
  CONSTRAINT uq_gateway_receipt_invoice UNIQUE(transaction_code),
  CONSTRAINT fk_gateway_receipt_payment FOREIGN KEY(transaction_code) REFERENCES payment_transactions(transaction_code)
) ENGINE=InnoDB;

CREATE TABLE vnpay_orders (
  transaction_code VARCHAR(48) PRIMARY KEY,
  amount_vnd BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_vnpay_invoice FOREIGN KEY(transaction_code) REFERENCES payment_transactions(transaction_code)
) ENGINE=InnoDB;
