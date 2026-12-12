CREATE TABLE fuel_entry (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,shipment_id BIGINT NOT NULL,customer_id BIGINT NOT NULL,customer_name VARCHAR(100) NOT NULL,origin VARCHAR(200) NOT NULL,destination VARCHAR(200) NOT NULL,plate_number VARCHAR(20) NOT NULL,revision INT NOT NULL,
 opening_liters DECIMAL(12,3) NOT NULL,refilled_liters DECIMAL(12,3) NOT NULL,
 closing_liters DECIMAL(12,3) NOT NULL,removed_liters DECIMAL(12,3) NOT NULL,consumed_liters DECIMAL(12,3) NOT NULL,
 evidence_reference VARCHAR(500) NOT NULL,submitted_by_id BIGINT NOT NULL,submitted_by_name VARCHAR(100) NOT NULL,submitted_at DATETIME(6) NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',reviewed_by_id BIGINT,reviewed_by_name VARCHAR(100),reviewed_at DATETIME(6),review_note VARCHAR(500),
 factor_kg_per_liter DECIMAL(16,10),factor_version VARCHAR(100),factor_source VARCHAR(500),co2_kg DECIMAL(14,3),
 UNIQUE(shipment_id,revision),
 CHECK(status IN('SUBMITTED','APPROVED','REJECTED')),CHECK(consumed_liters>0),
 CHECK(opening_liters>=0 AND refilled_liters>=0 AND closing_liters>=0 AND removed_liters>=0),
 CHECK(consumed_liters=opening_liters+refilled_liters-closing_liters-removed_liters),
 CHECK(reviewed_by_id IS NULL OR reviewed_by_id<>submitted_by_id)
) ENGINE=InnoDB;
