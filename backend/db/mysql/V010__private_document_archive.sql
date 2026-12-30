-- Immutable content addresses; only service accounts can read this table.
CREATE TABLE private_document_archive (
  sha256 CHAR(64) PRIMARY KEY,
  document_bytes MEDIUMBLOB NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0,
  available_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  lease_until DATETIME(6) NULL,
  lease_token CHAR(36) NULL,
  public_id VARCHAR(200) NULL,
  archived_at DATETIME(6) NULL,
  CONSTRAINT ck_private_archive_status CHECK(status IN('PENDING','PROCESSING','ARCHIVED','FAILED')),
  INDEX ix_private_archive_work(status,available_at)
) ENGINE=InnoDB;
