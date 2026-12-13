-- Existing receipts retain their bookkeeping history but are not re-labelled bank verified.
ALTER TABLE hub_shipper_cod_remittance
 ADD COLUMN confirmation_status VARCHAR(30) NOT NULL DEFAULT 'LEGACY_UNVERIFIED',
 ADD COLUMN requested_by VARCHAR(100) NULL,
 ADD COLUMN confirmed_at DATETIME(6) NULL,
 ADD COLUMN confirmation_reference VARCHAR(300) NULL;
CREATE INDEX hub_cod_pending ON hub_shipper_cod_remittance(shipper_code,confirmation_status);
ALTER TABLE container_cargo_manifest_item
 ADD COLUMN cod_confirmed_by VARCHAR(100) NULL,
 ADD COLUMN cod_confirmed_at DATETIME(6) NULL,
 ADD COLUMN cod_confirmation_reference VARCHAR(300) NULL;
