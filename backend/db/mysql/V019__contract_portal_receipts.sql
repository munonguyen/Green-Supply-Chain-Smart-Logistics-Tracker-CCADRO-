-- Delivery evidence is independent of optional email notifications. Never marks email SENT.
CREATE TABLE contract_portal_receipts (
    contract_number VARCHAR(48) NOT NULL,
    recipient_username VARCHAR(60) NOT NULL,
    document_sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    received_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (contract_number, recipient_username, document_sha256)
);
