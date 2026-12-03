-- Opt-in synthetic local fixtures; not proof of a qualified driver or paid invoice.
INSERT INTO vehicle (
  id,
  vehicle_code,
  plate_number,
  fuel_type,
  euro_standard,
  max_payload_tons,
  empty_weight_tons,
  status
)
VALUES
  (
    'a0000000-0000-0000-0000-000000000001',
    'V001',
    '51C-888.99',
    'DIESEL',
    'EURO_5',
    20.00,
    8.00,
    'AVAILABLE'
  ) ON DUPLICATE KEY UPDATE id=vehicle.id;

INSERT INTO driver (
  id,
  driver_code,
  full_name,
  phone,
  license_number,
  status
)
VALUES
  (
    'b0000000-0000-0000-0000-000000000001',
    'D001',
    'Nguyen Van Tai',
    '0901234567',
    'FC-79102456',
    'AVAILABLE'
  ) ON DUPLICATE KEY UPDATE id=driver.id;

INSERT INTO shipment (
  id,
  shipment_code,
  customer_id,
  origin_name,
  origin_address,
  origin_geom,
  destination_name,
  destination_address,
  destination_geom,
  cargo_weight_tons,
  cargo_volume_m3,
  required_delivery_time,
  status,
  assigned_vehicle_id,
  assigned_driver_id
)
VALUES
  (
    'c0000000-0000-0000-0000-000000000001',
    'SH001',
    'CUST-LOGIX-01',
    'Cang Cat Lai (Cat Lai Port)',
    'Nguyen Thi Dinh, District 2, Ho Chi Minh City',
    ST_SRID(POINT(106.795677, 10.762622), 4326),
    'VSIP 1 Binh Duong',
    'Dai lo Huu Nghi, Thuan An, Binh Duong',
    ST_SRID(POINT(106.697426, 10.931215), 4326),
    15.00,
    32.00,
    CURRENT_TIMESTAMP() + INTERVAL '8' HOUR,
    'PLANNED',
    'a0000000-0000-0000-0000-000000000001',
    'b0000000-0000-0000-0000-000000000001'
  ) ON DUPLICATE KEY UPDATE id=shipment.id;

INSERT INTO emission_factor (
  id,
  factor_code,
  fuel_type,
  vehicle_category,
  euro_standard,
  empty_factor_kg_per_km,
  full_factor_kg_per_km,
  default_tonne_km_factor,
  source_reference,
  is_active
)
VALUES
  (
    'd0000000-0000-0000-0000-000000000001',
    'EF001',
    'DIESEL',
    'HEAVY_DUTY_TRUCK',
    'EURO_5',
    0.620000,
    0.950000,
    0.080000,
    'GLEC_FRAMEWORK_V3',
    TRUE
  ) ON DUPLICATE KEY UPDATE id=emission_factor.id;

INSERT INTO carbon_benchmark (
  id,
  benchmark_name,
  origin_zone,
  destination_zone,
  average_co2e_per_tonne_km,
  best_in_class_co2e_per_tonne_km,
  period_month
)
VALUES
  (
    'e0000000-0000-0000-0000-000000000001',
    'HCMC to Binh Duong Heavy Industrial Corridor',
    'HCMC_PORT_CLUSTER',
    'BINH_DUONG_VSIP_CLUSTER',
    0.082000,
    0.068000,
    DATE_FORMAT(CURRENT_DATE, '%Y-%m')
  ) ON DUPLICATE KEY UPDATE id=carbon_benchmark.id;

INSERT INTO trip (
  id,
  trip_code,
  shipment_id,
  vehicle_id,
  driver_id,
  start_time,
  status,
  actual_distance_meters
)
VALUES
  (
    'f0000000-0000-0000-0000-000000000001',
    'TRIP-SH001',
    'c0000000-0000-0000-0000-000000000001',
    'a0000000-0000-0000-0000-000000000001',
    'b0000000-0000-0000-0000-000000000001',
    CURRENT_TIMESTAMP(),
    'EN_ROUTE',
    14200.00
  ) ON DUPLICATE KEY UPDATE id=trip.id;
