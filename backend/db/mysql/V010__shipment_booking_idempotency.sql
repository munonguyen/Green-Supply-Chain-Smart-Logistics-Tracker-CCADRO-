-- A retry of the same customer request must not create a second shipment.
-- Claim, payload fingerprint and shipment insert are committed in one transaction.
CREATE TABLE shipment_booking_request (
  customer_id VARCHAR(50) NOT NULL,
  request_key VARCHAR(64) NOT NULL,
  payload_hash CHAR(64) NOT NULL,
  shipment_id CHAR(36),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (customer_id, request_key),
  FOREIGN KEY (shipment_id) REFERENCES shipment(id)
) ENGINE=InnoDB;
