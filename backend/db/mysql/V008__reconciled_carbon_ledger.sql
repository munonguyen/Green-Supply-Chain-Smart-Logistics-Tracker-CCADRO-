-- Reconciled-energy accounting. No production factors are seeded or inferred.
ALTER TABLE carbon_report_export MODIFY total_co2e_kg DECIMAL(20,8) NOT NULL DEFAULT 0;
CREATE TABLE carbon_evidence_revision (
 id CHAR(36) PRIMARY KEY,kind VARCHAR(24) NOT NULL,trip_id CHAR(36),
 definition_json LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL CHECK(JSON_VALID(definition_json)),content_hash CHAR(64) NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',submitted_by VARCHAR(120) NOT NULL,
 reviewed_by VARCHAR(120),review_reference VARCHAR(2000),reviewed_at DATETIME(6),
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 factor_identity VARCHAR(225) GENERATED ALWAYS AS
   (IF(kind='FACTOR',CONCAT(JSON_UNQUOTE(JSON_EXTRACT(definition_json,'$.code')),':',JSON_UNQUOTE(JSON_EXTRACT(definition_json,'$.version'))),NULL)) STORED,
 approved_trip_kind VARCHAR(80) GENERATED ALWAYS AS
   (IF(status='APPROVED' AND trip_id IS NOT NULL,CONCAT(trip_id,':',kind),NULL)) STORED,
 UNIQUE(approved_trip_kind),UNIQUE(factor_identity),FOREIGN KEY(trip_id) REFERENCES trip(id),
 CHECK(kind IN('FACTOR','OPERATIONS','ELECTRICITY')),
 CHECK((kind='FACTOR' AND trip_id IS NULL) OR (kind<>'FACTOR' AND trip_id IS NOT NULL)),
 CHECK(status IN('SUBMITTED','APPROVED','REJECTED','SUPERSEDED','WITHDRAWN')),
 CHECK(status='SUBMITTED' OR (reviewed_by IS NOT NULL AND review_reference IS NOT NULL AND reviewed_at IS NOT NULL)),
 CHECK(reviewed_by IS NULL OR LOWER(reviewed_by)<>LOWER(submitted_by))
) ENGINE=InnoDB;
CREATE INDEX ix_carbon_evidence_trip ON carbon_evidence_revision(trip_id,kind,created_at,id);
CREATE TABLE carbon_ledger_run (
 id CHAR(36) PRIMARY KEY,trip_id CHAR(36) NOT NULL,version BIGINT NOT NULL,previous_id CHAR(36),
 fuel_observation_id CHAR(36),electricity_evidence_id CHAR(36),operations_evidence_id CHAR(36) NOT NULL,
 input_snapshot_json LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL CHECK(JSON_VALID(input_snapshot_json)),output_json LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL CHECK(JSON_VALID(output_json)),dataset_hash CHAR(64) NOT NULL,
 published_by VARCHAR(120) NOT NULL,created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE(trip_id,version),UNIQUE(trip_id,dataset_hash),
 FOREIGN KEY(trip_id) REFERENCES trip(id),FOREIGN KEY(previous_id) REFERENCES carbon_ledger_run(id),
 FOREIGN KEY(fuel_observation_id) REFERENCES trip_energy_observation(id),
 FOREIGN KEY(electricity_evidence_id) REFERENCES carbon_evidence_revision(id),
 FOREIGN KEY(operations_evidence_id) REFERENCES carbon_evidence_revision(id),
 CHECK(version>0),CHECK((fuel_observation_id IS NULL)<>(electricity_evidence_id IS NULL))
) ENGINE=InnoDB;
CREATE TABLE carbon_current_ledger (
 trip_id CHAR(36) PRIMARY KEY,run_id CHAR(36) NOT NULL UNIQUE,
 FOREIGN KEY(trip_id) REFERENCES trip(id),FOREIGN KEY(run_id) REFERENCES carbon_ledger_run(id)
) ENGINE=InnoDB;
CREATE TABLE carbon_ledger_report (
 id CHAR(36) PRIMARY KEY,snapshot_json LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL CHECK(JSON_VALID(snapshot_json)),content_hash CHAR(64) NOT NULL,
 exported_by VARCHAR(120) NOT NULL,created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
DELIMITER $$
CREATE TRIGGER carbon_evidence_hash BEFORE INSERT ON carbon_evidence_revision FOR EACH ROW
BEGIN
 IF NEW.content_hash<>SHA2(NEW.definition_json,256) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Carbon evidence hash mismatch'; END IF;
END$$
CREATE TRIGGER carbon_ledger_hash BEFORE INSERT ON carbon_ledger_run FOR EACH ROW
BEGIN
 IF NEW.dataset_hash<>SHA2(NEW.input_snapshot_json,256) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Carbon ledger input hash mismatch'; END IF;
END$$
CREATE TRIGGER carbon_report_hash BEFORE INSERT ON carbon_ledger_report FOR EACH ROW
BEGIN
 IF NEW.content_hash<>SHA2(NEW.snapshot_json,256) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Carbon report hash mismatch'; END IF;
END$$
CREATE TRIGGER carbon_evidence_no_delete BEFORE DELETE ON carbon_evidence_revision FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Carbon evidence is append-only'; END$$
CREATE TRIGGER carbon_evidence_immutable BEFORE UPDATE ON carbon_evidence_revision FOR EACH ROW
BEGIN
 IF NOT(NEW.id<=>OLD.id AND NEW.kind<=>OLD.kind AND NEW.trip_id<=>OLD.trip_id
 AND NEW.definition_json<=>OLD.definition_json AND NEW.content_hash<=>OLD.content_hash
 AND NEW.submitted_by<=>OLD.submitted_by AND NEW.created_at<=>OLD.created_at) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Create a new carbon evidence revision'; END IF;
 IF NOT((OLD.status='SUBMITTED' AND NEW.status IN('APPROVED','REJECTED'))
 OR(OLD.status='APPROVED' AND NEW.status IN('SUPERSEDED','WITHDRAWN')
 AND NEW.reviewed_by<=>OLD.reviewed_by AND NEW.review_reference<=>OLD.review_reference
 AND NEW.reviewed_at<=>OLD.reviewed_at)) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid carbon evidence transition'; END IF;
END$$
CREATE TRIGGER carbon_ledger_no_update BEFORE UPDATE ON carbon_ledger_run FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Create a new carbon ledger revision'; END$$
CREATE TRIGGER carbon_ledger_no_delete BEFORE DELETE ON carbon_ledger_run FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Carbon ledger history cannot be deleted'; END$$
CREATE TRIGGER carbon_report_no_update BEFORE UPDATE ON carbon_ledger_report FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Carbon reports are immutable snapshots'; END$$
CREATE TRIGGER carbon_report_no_delete BEFORE DELETE ON carbon_ledger_report FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Carbon report history cannot be deleted'; END$$
DELIMITER ;
