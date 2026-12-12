CREATE TABLE vehicle (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,plate_number VARCHAR(20) NOT NULL UNIQUE,
 max_payload_tons DECIMAL(10,2) NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,
 CHECK(max_payload_tons>0)
) ENGINE=InnoDB;
CREATE TABLE shipment (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,version BIGINT NOT NULL DEFAULT 0,
 customer_id BIGINT NOT NULL,customer_name VARCHAR(100) NOT NULL,driver_id BIGINT,driver_name VARCHAR(100),vehicle_id BIGINT,
 origin VARCHAR(200) NOT NULL,destination VARCHAR(200) NOT NULL,cargo_weight_tons DECIMAL(10,2) NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'NEW',created_at DATETIME(6) NOT NULL,
 started_at DATETIME(6),delivered_at DATETIME(6),completed_at DATETIME(6),recipient_name VARCHAR(100),
 total_distance_km DECIMAL(12,3),empty_distance_km DECIMAL(12,3),
 active_vehicle_id BIGINT GENERATED ALWAYS AS (IF(status IN('ASSIGNED','IN_TRANSIT','DELIVERED'),vehicle_id,NULL)) STORED,
 active_driver_id BIGINT GENERATED ALWAYS AS (IF(status IN('ASSIGNED','IN_TRANSIT','DELIVERED'),driver_id,NULL)) STORED,
 UNIQUE(active_vehicle_id),UNIQUE(active_driver_id),
 FOREIGN KEY(vehicle_id) REFERENCES vehicle(id),
 CHECK(status IN('NEW','ASSIGNED','IN_TRANSIT','DELIVERED','COMPLETED','CANCELLED')),
 CHECK(cargo_weight_tons>0),CHECK(empty_distance_km IS NULL OR (empty_distance_km>=0 AND empty_distance_km<=total_distance_km))
) ENGINE=InnoDB;
CREATE INDEX ix_shipment_customer ON shipment(customer_id,id);
CREATE INDEX ix_shipment_driver ON shipment(driver_id,id);
