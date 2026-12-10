-- Each warehouse has exactly one immutable inventory authority.
CREATE TABLE warehouse_registry (
 code VARCHAR(40) PRIMARY KEY,owner_customer_id VARCHAR(100) NOT NULL,
 authority VARCHAR(16) NOT NULL,external_key_alias VARCHAR(80),created_by VARCHAR(120) NOT NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 CHECK(authority IN('INTERNAL','EXTERNAL')),
 CHECK((authority='INTERNAL' AND external_key_alias IS NULL) OR (authority='EXTERNAL' AND external_key_alias IS NOT NULL))
) ENGINE=InnoDB;
CREATE TABLE warehouse_balance (
 id CHAR(36) PRIMARY KEY,warehouse_code VARCHAR(40) NOT NULL,sku_code VARCHAR(100) NOT NULL,
 lot_code VARCHAR(100) NOT NULL DEFAULT '',unit_code VARCHAR(30) NOT NULL,expires_on DATE,
 on_hand DECIMAL(18,6) NOT NULL DEFAULT 0,allocated DECIMAL(18,6) NOT NULL DEFAULT 0,
 UNIQUE KEY uq_warehouse_stock(warehouse_code,sku_code,lot_code,unit_code),
 FOREIGN KEY(warehouse_code) REFERENCES warehouse_registry(code),
 CHECK(on_hand>=0 AND allocated>=0 AND allocated<=on_hand)
) ENGINE=InnoDB;
CREATE TABLE warehouse_release (
 id CHAR(36) PRIMARY KEY,warehouse_code VARCHAR(40) NOT NULL,reference_code VARCHAR(120) NOT NULL,
 shipment_id CHAR(36) NOT NULL,container_code VARCHAR(50) NOT NULL,state VARCHAR(24) NOT NULL,
 source_revision VARCHAR(80),source_issued_at DATETIME(6),source_payload_hash CHAR(64) NOT NULL,
 source_document LONGTEXT,source_signature CHAR(64),
 signature_verified BOOLEAN NOT NULL DEFAULT FALSE,expires_at DATETIME(6),
 created_by VARCHAR(120) NOT NULL,created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 loaded_by VARCHAR(120),load_reference VARCHAR(2000),loaded_at DATETIME(6),issued_at DATETIME(6),
 UNIQUE KEY uq_warehouse_release_ref(warehouse_code,reference_code),
 FOREIGN KEY(warehouse_code) REFERENCES warehouse_registry(code),FOREIGN KEY(shipment_id) REFERENCES shipment(id),
 FOREIGN KEY(container_code) REFERENCES container(container_code),
 CHECK(state IN('ALLOCATED','LOADED','ISSUED','CANCELLED','PARTIAL_RETURN','RETURNED'))
) ENGINE=InnoDB;
CREATE INDEX ix_warehouse_release_container ON warehouse_release(container_code,shipment_id,state);
CREATE TABLE warehouse_release_line (
 id CHAR(36) PRIMARY KEY,release_id CHAR(36) NOT NULL,manifest_item_id CHAR(36) NOT NULL,
 stock_id CHAR(36),sku_code VARCHAR(100) NOT NULL,lot_code VARCHAR(100) NOT NULL DEFAULT '',unit_code VARCHAR(30) NOT NULL,
 quantity DECIMAL(18,6) NOT NULL,loaded_quantity DECIMAL(18,6),returned_quantity DECIMAL(18,6) NOT NULL DEFAULT 0,
 FOREIGN KEY(release_id) REFERENCES warehouse_release(id),FOREIGN KEY(manifest_item_id) REFERENCES container_cargo_manifest_item(id),
 FOREIGN KEY(stock_id) REFERENCES warehouse_balance(id),CHECK(quantity>0 AND returned_quantity>=0 AND returned_quantity<=quantity),
 CHECK(loaded_quantity IS NULL OR loaded_quantity=quantity)
) ENGINE=InnoDB;
CREATE INDEX ix_warehouse_release_manifest ON warehouse_release_line(manifest_item_id,release_id);
CREATE TABLE warehouse_load_check (
 release_id CHAR(36) NOT NULL,manifest_item_id CHAR(36) NOT NULL,parcel_count INT NOT NULL,weight_kg DECIMAL(16,6) NOT NULL,
 PRIMARY KEY(release_id,manifest_item_id),FOREIGN KEY(release_id) REFERENCES warehouse_release(id),
 FOREIGN KEY(manifest_item_id) REFERENCES container_cargo_manifest_item(id),CHECK(parcel_count>0 AND weight_kg>0)
) ENGINE=InnoDB;
CREATE TABLE warehouse_event (
 id CHAR(36) PRIMARY KEY,warehouse_code VARCHAR(40) NOT NULL,kind VARCHAR(40) NOT NULL,reference_code VARCHAR(120) NOT NULL,
 request_hash CHAR(64) NOT NULL,result_id CHAR(36),evidence_reference VARCHAR(2000),actor VARCHAR(120) NOT NULL,trace_id VARCHAR(32),
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE KEY uq_warehouse_event(warehouse_code,kind,reference_code),FOREIGN KEY(warehouse_code) REFERENCES warehouse_registry(code)
) ENGINE=InnoDB;
CREATE TABLE warehouse_movement (
 id CHAR(36) PRIMARY KEY,event_id CHAR(36) NOT NULL,stock_id CHAR(36) NOT NULL,release_line_id CHAR(36),
 on_hand_delta DECIMAL(18,6) NOT NULL,allocated_delta DECIMAL(18,6) NOT NULL,
 FOREIGN KEY(event_id) REFERENCES warehouse_event(id),FOREIGN KEY(stock_id) REFERENCES warehouse_balance(id),
 FOREIGN KEY(release_line_id) REFERENCES warehouse_release_line(id)
) ENGINE=InnoDB;
CREATE TABLE container_manifest_receipt (
 id CHAR(36) PRIMARY KEY,container_code VARCHAR(50) NOT NULL,shipment_code VARCHAR(50) NOT NULL,
 hub_code VARCHAR(40) NOT NULL,parcel_count INT NOT NULL,weight_kg DECIMAL(16,6) NOT NULL,
 seal_number VARCHAR(120) NOT NULL,evidence_reference VARCHAR(2000) NOT NULL,received_by VARCHAR(120) NOT NULL,
 manifest_hash CHAR(64) NOT NULL,received_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE KEY uq_manifest_receipt(container_code,shipment_code),FOREIGN KEY(container_code) REFERENCES container(container_code),
 CHECK(parcel_count>0 AND weight_kg>0)
) ENGINE=InnoDB;
DELIMITER $$
CREATE TRIGGER warehouse_registry_immutable BEFORE UPDATE ON warehouse_registry FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Create a new warehouse code to change inventory authority'; END$$
CREATE TRIGGER warehouse_event_immutable BEFORE UPDATE ON warehouse_event FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Warehouse audit events are immutable'; END$$
CREATE TRIGGER warehouse_event_no_delete BEFORE DELETE ON warehouse_event FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Warehouse audit events cannot be deleted'; END$$
CREATE TRIGGER warehouse_movement_immutable BEFORE UPDATE ON warehouse_movement FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Post a reversal; do not overwrite warehouse movements'; END$$
CREATE TRIGGER warehouse_movement_no_delete BEFORE DELETE ON warehouse_movement FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Warehouse movements cannot be deleted'; END$$
CREATE TRIGGER container_manifest_receipt_immutable BEFORE UPDATE ON container_manifest_receipt FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Physical receipt evidence is immutable'; END$$
CREATE TRIGGER container_manifest_receipt_no_delete BEFORE DELETE ON container_manifest_receipt FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Physical receipt evidence cannot be deleted'; END$$
DELIMITER ;

-- Protect shared tables even when a different service performs the mutation.
DELIMITER $$
CREATE TRIGGER warehouse_shipment_delete_guard BEFORE UPDATE ON shipment FOR EACH ROW
BEGIN
 IF NEW.is_deleted AND NOT OLD.is_deleted AND EXISTS(
  SELECT 1 FROM warehouse_release WHERE shipment_id=OLD.id AND state IN('ALLOCATED','LOADED','ISSUED','PARTIAL_RETURN'))
 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Resolve active warehouse releases before deleting shipment'; END IF;
END$$
CREATE TRIGGER warehouse_container_assignment_guard BEFORE UPDATE ON container FOR EACH ROW
BEGIN
 IF ((NEW.is_deleted AND NOT OLD.is_deleted) OR NOT (NEW.assigned_shipment_id <=> OLD.assigned_shipment_id)
     OR NOT (NEW.assigned_shipment_code <=> OLD.assigned_shipment_code)) AND EXISTS(
  SELECT 1 FROM warehouse_release WHERE container_code=OLD.container_code AND state IN('ALLOCATED','LOADED','ISSUED','PARTIAL_RETURN'))
 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Resolve active warehouse releases before replacing container assignment'; END IF;
END$$
CREATE TRIGGER warehouse_manifest_identity_guard BEFORE UPDATE ON container_cargo_manifest_item FOR EACH ROW
BEGIN
 IF (NOT (NEW.container_code <=> OLD.container_code) OR NOT (NEW.shipment_code <=> OLD.shipment_code)
  OR NEW.is_deleted<>OLD.is_deleted OR NEW.weight_kg<>OLD.weight_kg OR NEW.parcel_count<>OLD.parcel_count
  OR NOT (NEW.required_temp_c <=> OLD.required_temp_c) OR NEW.requires_cold_chain<>OLD.requires_cold_chain) AND EXISTS(
  SELECT 1 FROM warehouse_release_line l JOIN warehouse_release r ON r.id=l.release_id
  WHERE l.manifest_item_id=OLD.id AND r.state IN('ALLOCATED','LOADED','ISSUED','PARTIAL_RETURN'))
 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Resolve active warehouse releases before changing manifest identity or quantities'; END IF;
END$$
DELIMITER ;
