-- Never promote legacy distance estimates to measured fuel or claim an unevidenced accuracy.
ALTER TABLE emission_calculation MODIFY total_co2e_kg DECIMAL(12,4) NULL,
 ADD accounting_boundary VARCHAR(20) NOT NULL DEFAULT 'UNSPECIFIED';
ALTER TABLE emission_factor ADD accounting_boundary VARCHAR(20) NOT NULL DEFAULT 'UNSPECIFIED',
 ADD ttw_kg_per_tonne_km DECIMAL(12,8) NULL,ADD wtt_kg_per_tonne_km DECIMAL(12,8) NULL;
ALTER TABLE carbon_benchmark_result MODIFY carbon_reduction_percent DECIMAL(6,2) NULL;
CREATE TABLE vehicle_energy_profile (
 id CHAR(36) PRIMARY KEY,vehicle_id CHAR(36) NOT NULL,revision BIGINT NOT NULL,
 model_key CHAR(64) NOT NULL,parameters_json JSON NOT NULL,evidence_reference VARCHAR(2000) NOT NULL,
 created_by VARCHAR(120) NOT NULL,created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 CONSTRAINT uq_energy_vehicle_revision UNIQUE(vehicle_id,revision),
 CONSTRAINT fk_energy_profile_vehicle FOREIGN KEY(vehicle_id) REFERENCES vehicle(id)
) ENGINE=InnoDB;
CREATE INDEX ix_energy_profile_current ON vehicle_energy_profile(vehicle_id,revision DESC);
CREATE TABLE trip_energy_observation (
 id CHAR(36) PRIMARY KEY,trip_id CHAR(36) NOT NULL,profile_id CHAR(36) NOT NULL,
 measured_from DATETIME(6) NOT NULL,measured_to DATETIME(6) NOT NULL,method VARCHAR(40) NOT NULL,
 actual_main_liters DECIMAL(16,6) NOT NULL,actual_auxiliary_liters DECIMAL(16,6) NULL,
 base_predicted_main_liters DOUBLE NOT NULL,payload_kg DOUBLE NOT NULL,idle_share DOUBLE NOT NULL,
 profile_frozen_before_trip BOOLEAN NOT NULL,feature_quality VARCHAR(50) NOT NULL,
 conditions_json JSON NOT NULL,measurement_json JSON NOT NULL,evidence_reference VARCHAR(2000) NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',submitted_by VARCHAR(120) NOT NULL,
 reviewed_by VARCHAR(120),review_reference VARCHAR(2000),reviewed_at DATETIME(6),
 submitted_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 approved_trip CHAR(36) GENERATED ALWAYS AS (IF(status='APPROVED',trip_id,NULL)) STORED,
 CONSTRAINT uq_energy_approved_trip UNIQUE(approved_trip),
 CONSTRAINT fk_energy_observation_trip FOREIGN KEY(trip_id) REFERENCES trip(id),
 CONSTRAINT fk_energy_observation_profile FOREIGN KEY(profile_id) REFERENCES vehicle_energy_profile(id),
 CHECK(actual_main_liters>=0),CHECK(actual_auxiliary_liters IS NULL OR actual_auxiliary_liters>=0),
 CHECK(status IN('SUBMITTED','APPROVED','REJECTED','SUPERSEDED')),CHECK(measured_to>measured_from),
 CHECK(method IN('CAN_CONSUMED_COUNTER','TANK_BALANCE')),
 CHECK(reviewed_by IS NULL OR LOWER(reviewed_by)<>LOWER(submitted_by))
) ENGINE=InnoDB;
CREATE INDEX ix_energy_observation_profile ON trip_energy_observation(profile_id,status,measured_to,id);
CREATE INDEX ix_energy_observation_page ON trip_energy_observation(submitted_at DESC,id DESC);
CREATE TABLE energy_model_validation (
 id CHAR(36) PRIMARY KEY,profile_id CHAR(36) NOT NULL,dataset_hash CHAR(64) NOT NULL,
 status VARCHAR(40) NOT NULL,report_json JSON NOT NULL,created_by VARCHAR(120) NOT NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 CONSTRAINT uq_energy_validation_dataset UNIQUE(profile_id,dataset_hash),
 CONSTRAINT fk_energy_validation_profile FOREIGN KEY(profile_id) REFERENCES vehicle_energy_profile(id)
) ENGINE=InnoDB;
CREATE INDEX ix_energy_validation_current ON energy_model_validation(profile_id,created_at DESC,id DESC);
CREATE TABLE energy_audit_event (
 id CHAR(36) PRIMARY KEY,reference_id CHAR(36) NOT NULL,action VARCHAR(40) NOT NULL,actor VARCHAR(120) NOT NULL,
 trace_id VARCHAR(32),created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
CREATE INDEX ix_energy_audit_reference ON energy_audit_event(reference_id,created_at,id);
DELIMITER $$
CREATE TRIGGER energy_observation_no_delete BEFORE DELETE ON trip_energy_observation FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Fuel measurement evidence is append-only'; END$$
CREATE TRIGGER energy_observation_immutable BEFORE UPDATE ON trip_energy_observation FOR EACH ROW
BEGIN
 IF NOT(NEW.id<=>OLD.id AND NEW.trip_id<=>OLD.trip_id AND NEW.profile_id<=>OLD.profile_id
 AND NEW.measured_from<=>OLD.measured_from AND NEW.measured_to<=>OLD.measured_to AND NEW.method<=>OLD.method
 AND NEW.actual_main_liters<=>OLD.actual_main_liters AND NEW.actual_auxiliary_liters<=>OLD.actual_auxiliary_liters
 AND NEW.base_predicted_main_liters<=>OLD.base_predicted_main_liters AND NEW.payload_kg<=>OLD.payload_kg
 AND NEW.profile_frozen_before_trip<=>OLD.profile_frozen_before_trip AND NEW.feature_quality<=>OLD.feature_quality
 AND NEW.idle_share<=>OLD.idle_share AND NEW.conditions_json<=>OLD.conditions_json
 AND NEW.measurement_json<=>OLD.measurement_json AND NEW.evidence_reference<=>OLD.evidence_reference
 AND NEW.submitted_by<=>OLD.submitted_by AND NEW.submitted_at<=>OLD.submitted_at) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Fuel observation content is immutable'; END IF;
 IF NOT((OLD.status='SUBMITTED' AND NEW.status IN('APPROVED','REJECTED'))
 OR(OLD.status='APPROVED' AND NEW.status='SUPERSEDED')) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid fuel observation transition'; END IF;
END$$
CREATE TRIGGER energy_profile_no_update BEFORE UPDATE ON vehicle_energy_profile FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Create a new energy profile revision'; END$$
CREATE TRIGGER energy_profile_no_delete BEFORE DELETE ON vehicle_energy_profile FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Energy profile history cannot be deleted'; END$$
CREATE TRIGGER energy_validation_no_update BEFORE UPDATE ON energy_model_validation FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Validation results are immutable'; END$$
CREATE TRIGGER energy_validation_no_delete BEFORE DELETE ON energy_model_validation FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Validation results cannot be deleted'; END$$
CREATE TRIGGER energy_audit_no_update BEFORE UPDATE ON energy_audit_event FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Energy audit events are append-only'; END$$
CREATE TRIGGER energy_audit_no_delete BEFORE DELETE ON energy_audit_event FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Energy audit events are append-only'; END$$
DELIMITER ;
