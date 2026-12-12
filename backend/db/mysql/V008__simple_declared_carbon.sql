-- Intern workflow: delivery is distinct from whole-trip completion; GPS stays separate.
ALTER TABLE trip
  ADD COLUMN declared_distance_km DECIMAL(12,3) NULL,
  ADD COLUMN empty_running_distance_km DECIMAL(12,3) NULL;
ALTER TABLE emission_calculation
  ADD COLUMN fuel_consumed_liters DECIMAL(12,3) NULL,
  ADD COLUMN fuel_evidence_reference VARCHAR(500) NULL,
  ADD COLUMN ttw_co2_kg DECIMAL(14,4) NULL,
  ADD COLUMN factor_kg_co2_per_liter DECIMAL(15,10) NULL,
  ADD COLUMN factor_source VARCHAR(500) NULL;
ALTER TABLE carbon_report_export
  MODIFY COLUMN total_co2e_kg DECIMAL(14,4) NULL,
  ADD COLUMN total_co2_kg DECIMAL(14,4) NULL;
CREATE INDEX idx_calculation_trip_version ON emission_calculation(trip_id,version_number);
ALTER TABLE emission_calculation ADD COLUMN activity_ended_at DATETIME(6) NULL;
ALTER TABLE proof_of_delivery MODIFY COLUMN actual_distance_km DECIMAL(10,3) NULL;
