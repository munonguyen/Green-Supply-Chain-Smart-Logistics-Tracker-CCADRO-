-- MySQL 8.4 schema. Snapshot of PostgreSQL V001–V069; original history remains archived.

-- IDs are printable UUIDs; timestamps are UTC DATETIME(6); all monetary decimals remain exact.

SET NAMES utf8mb4 COLLATE utf8mb4_0900_bin;

SET time_zone = '+00:00';

CREATE TABLE `hub_accounts` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `account_code` VARCHAR(40) NOT NULL,
  `user_id` CHAR(36) NULL,
  `username` VARCHAR(50) NOT NULL,
  `password_hash` VARCHAR(255) NOT NULL,
  `password_algo` VARCHAR(30) NOT NULL DEFAULT 'BCRYPT-10',
  `full_name` VARCHAR(150) NOT NULL,
  `email` VARCHAR(120) NOT NULL,
  `phone` VARCHAR(40) NULL,
  `functional_role` VARCHAR(40) NOT NULL,
  `assigned_hub_code` VARCHAR(40) NULL,
  `assigned_shipper_code` VARCHAR(40) NULL,
  `scope_summary` VARCHAR(300) NOT NULL,
  `can_ingest_manifest` BOOLEAN NOT NULL DEFAULT false,
  `can_assign_code_range` BOOLEAN NOT NULL DEFAULT false,
  `can_submit_photo_pod` BOOLEAN NOT NULL DEFAULT false,
  `can_manage_accounts` BOOLEAN NOT NULL DEFAULT false,
  `read_only_audit` BOOLEAN NOT NULL DEFAULT false,
  `max_session_minutes` INT NOT NULL DEFAULT 480,
  `failed_login_attempts` INT NOT NULL DEFAULT 0,
  `locked_until` DATETIME(6) NULL,
  `last_login_at` DATETIME(6) NULL,
  `last_login_ip` VARCHAR(60) NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  `created_by` VARCHAR(60) NOT NULL DEFAULT 'SYSTEM_SECURITY_SEED',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`account_code`,''),COALESCE(`username`,''),COALESCE(`full_name`,''),COALESCE(`email`,''),COALESCE(`functional_role`,''),COALESCE(`assigned_hub_code`,''),COALESCE(`assigned_shipper_code`,''),COALESCE(`scope_summary`,'')))) STORED,
  CONSTRAINT `hub_accounts_account_code_key` UNIQUE (`account_code`),
  CONSTRAINT `hub_accounts_email_key` UNIQUE (`email`),
  PRIMARY KEY (`id`),
  CONSTRAINT `hub_accounts_username_key` UNIQUE (`username`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `hub_auth_audit_logs` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `username` VARCHAR(60) NOT NULL,
  `functional_role` VARCHAR(40) NULL,
  `hub_code` VARCHAR(40) NULL,
  `event_type` VARCHAR(50) NOT NULL,
  `http_status` INT NOT NULL DEFAULT 200,
  `client_ip` VARCHAR(60) NULL DEFAULT '127.0.0.1',
  `detail` LONGTEXT NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`username`,''),COALESCE(`detail`,'')))) STORED,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `hub_functional_roles` (
  `role_code` VARCHAR(40) NOT NULL,
  `role_title` VARCHAR(150) NOT NULL,
  `portal_path` VARCHAR(60) NOT NULL DEFAULT '/shipper',
  `can_manage_hub_dispatch` BOOLEAN NOT NULL DEFAULT false,
  `can_assign_code_range` BOOLEAN NOT NULL DEFAULT false,
  `can_submit_photo_pod` BOOLEAN NOT NULL DEFAULT false,
  `can_provision_hub_accounts` BOOLEAN NOT NULL DEFAULT false,
  `is_read_only_audit` BOOLEAN NOT NULL DEFAULT false,
  `hub_isolation_level` VARCHAR(40) NOT NULL DEFAULT 'STRICT_SINGLE_HUB',
  `description` LONGTEXT NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`role_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `b2b_contracts` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `contract_number` VARCHAR(48) NOT NULL,
  `contract_type` VARCHAR(32) NOT NULL DEFAULT 'SPOT_TRIP',
  `parent_contract_number` VARCHAR(48) NULL,
  `shipment_code` VARCHAR(64) NULL,
  `customer_id` VARCHAR(100) NOT NULL,
  `customer_name` VARCHAR(200) NOT NULL,
  `signed_by_customer_user` VARCHAR(120) NULL,
  `customer_signature_hash` VARCHAR(128) NULL,
  `provider_name` VARCHAR(200) NOT NULL DEFAULT 'CCADRO GREEN LOGISTICS ALLIANCE',
  `corridor_scope` VARCHAR(220) NULL,
  `container_code` VARCHAR(40) NULL,
  `e_seal_number` VARCHAR(60) NULL,
  `vehicle_type` VARCHAR(140) NULL,
  `license_plate` VARCHAR(40) NULL,
  `sla_on_time_rate_pct` DOUBLE NOT NULL DEFAULT 98.5,
  `sla_max_temp_deviation_c` DOUBLE NOT NULL DEFAULT 2.0,
  `sla_penalty_pct_per_breach` DOUBLE NOT NULL DEFAULT 5.0,
  `min_co2_reduction_kg` DOUBLE NOT NULL DEFAULT 0.0,
  `credit_limit_vnd` BIGINT NOT NULL DEFAULT 500000000,
  `used_credit_vnd` BIGINT NOT NULL DEFAULT 0,
  `contract_value_vnd` BIGINT NOT NULL DEFAULT 0,
  `sla_penalty_deduction_vnd` BIGINT NOT NULL DEFAULT 0,
  `final_settlement_vnd` BIGINT NOT NULL DEFAULT 0,
  `payment_terms` VARCHAR(32) NOT NULL DEFAULT 'NET30',
  `contract_status` VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  `effective_from` DATETIME(6) NULL,
  `effective_to` DATETIME(6) NULL,
  `signed_at` DATETIME(6) NULL,
  `settled_at` DATETIME(6) NULL,
  `notes` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `version` BIGINT NOT NULL DEFAULT 0,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`contract_number`,''),COALESCE(`contract_type`,''),COALESCE(`shipment_code`,''),COALESCE(`customer_id`,''),COALESCE(`customer_name`,''),COALESCE(`corridor_scope`,''),COALESCE(`license_plate`,''),COALESCE(`contract_status`,'')))) STORED,
  CONSTRAINT `b2b_contracts_contract_number_key` UNIQUE (`contract_number`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `branches` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `branch_code` VARCHAR(40) NOT NULL,
  `branch_name` VARCHAR(180) NOT NULL,
  `region` VARCHAR(60) NOT NULL DEFAULT 'MIEN_NAM',
  `branch_type` VARCHAR(50) NOT NULL DEFAULT 'REGIONAL_HUB',
  `city` VARCHAR(100) NOT NULL,
  `address` LONGTEXT NULL,
  `phone` VARCHAR(30) NULL,
  `email` VARCHAR(100) NULL,
  `manager_username` VARCHAR(50) NULL,
  `manager_name` VARCHAR(120) NULL,
  `vehicle_capacity` INT NOT NULL DEFAULT 30,
  `monthly_revenue_target_vnd` BIGINT NOT NULL DEFAULT 500000000,
  `status` VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`branch_code`,''),COALESCE(`branch_name`,''),COALESCE(`city`,''),COALESCE(`region`,''),COALESCE(`manager_name`,''),COALESCE(`status`,'')))) STORED,
  CONSTRAINT `branches_branch_code_key` UNIQUE (`branch_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `business_email_inbox` (
  `id` CHAR(36) NOT NULL,
  `event_type` VARCHAR(64) NOT NULL,
  `aggregate_reference` VARCHAR(120) NOT NULL,
  `recipient_email` VARCHAR(255) NOT NULL,
  `payload_json` JSON NOT NULL,
  `status` VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  `attempts` INT NOT NULL DEFAULT 0,
  `next_attempt_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `processing_started_at` DATETIME(6) NULL,
  `provider_message_id` VARCHAR(255) NULL,
  `last_error` VARCHAR(500) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `sent_at` DATETIME(6) NULL,
  CONSTRAINT `business_email_inbox_status_check` CHECK ((((status) IN (('PENDING'), ('PROCESSING'), ('SENT'), ('FAILED'), ('REVIEW_REQUIRED'))))),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `business_email_outbox` (
  `id` CHAR(36) NOT NULL,
  `event_type` VARCHAR(64) NOT NULL,
  `aggregate_reference` VARCHAR(120) NOT NULL,
  `recipient_email` VARCHAR(255) NOT NULL,
  `payload_json` JSON NOT NULL,
  `status` VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  `attempts` INT NOT NULL DEFAULT 0,
  `next_attempt_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `last_error` VARCHAR(500) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `published_at` DATETIME(6) NULL,
  `traceparent` VARCHAR(55) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `business_email_retry_audit` (
  `id` CHAR(36) NOT NULL,
  `email_id` CHAR(36) NOT NULL,
  `actor` VARCHAR(120) NOT NULL,
  `evidence_reference` VARCHAR(2000) NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `carbon_benchmark` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `benchmark_name` VARCHAR(100) NOT NULL,
  `origin_zone` VARCHAR(100) NOT NULL,
  `destination_zone` VARCHAR(100) NOT NULL,
  `average_co2e_per_tonne_km` DECIMAL(10,6) NOT NULL,
  `best_in_class_co2e_per_tonne_km` DECIMAL(10,6) NOT NULL,
  `period_month` VARCHAR(7) NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `carbon_benchmark_result` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `trip_id` CHAR(36) NULL,
  `shipment_id` CHAR(36) NULL,
  `benchmark_corridor_id` CHAR(36) NULL,
  `benchmark_type` VARCHAR(50) NOT NULL DEFAULT 'EX_POST_MODELLED',
  `baseline_route_type` VARCHAR(50) NOT NULL DEFAULT 'SHORTEST_DISTANCE',
  `baseline_co2e_kg` DECIMAL(12,4) NOT NULL,
  `ccadro_co2e_kg` DECIMAL(12,4) NOT NULL,
  `carbon_reduction_percent` DECIMAL(6,2) NOT NULL,
  `time_tradeoff_minutes` DECIMAL(8,2) NULL DEFAULT 0,
  `distance_tradeoff_km` DECIMAL(10,3) NULL DEFAULT 0,
  `estimation_error_percent` DECIMAL(6,2) NULL,
  `comparability_status` VARCHAR(30) NOT NULL DEFAULT 'COMPARABLE',
  `confidence_score` DECIMAL(5,2) NULL DEFAULT 0.95,
  `limitations_notes` LONGTEXT NULL,
  `evaluated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `carbon_report_export` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `report_name` VARCHAR(200) NOT NULL,
  `export_format` VARCHAR(20) NOT NULL DEFAULT 'CSV',
  `filter_params_json` JSON NULL,
  `total_shipments_count` INT NOT NULL DEFAULT 0,
  `total_co2e_kg` DECIMAL(14,4) NOT NULL DEFAULT 0,
  `file_hash` VARCHAR(128) NULL,
  `exported_by` VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
  `exported_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`report_name`,''),COALESCE(`export_format`,''),COALESCE(`exported_by`,'')))) STORED,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `companies` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `company_code` VARCHAR(50) NOT NULL,
  `company_name` VARCHAR(200) NOT NULL,
  `tax_code` VARCHAR(40) NULL,
  `business_license_number` VARCHAR(80) NULL,
  `industry` VARCHAR(120) NULL,
  `company_type` VARCHAR(30) NOT NULL DEFAULT 'B2B_CUSTOMER',
  `company_phone` VARCHAR(30) NULL,
  `company_email` VARCHAR(120) NULL,
  `headquarters_address` LONGTEXT NULL,
  `representative_name` VARCHAR(120) NULL,
  `representative_title` VARCHAR(100) NULL,
  `credit_tier` VARCHAR(30) NOT NULL DEFAULT 'STANDARD',
  `credit_limit_vnd` BIGINT NOT NULL DEFAULT 0,
  `kyc_status` VARCHAR(30) NOT NULL DEFAULT 'VERIFIED',
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`company_code`,''),COALESCE(`company_name`,''),COALESCE(`tax_code`,''),COALESCE(`representative_name`,''),COALESCE(`company_email`,''),COALESCE(`company_phone`,''),COALESCE(`industry`,''),COALESCE(`kyc_status`,'')))) STORED,
  CONSTRAINT `companies_company_code_key` UNIQUE (`company_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `company_application_history` (
  `id` CHAR(36) NOT NULL,
  `application_id` CHAR(36) NOT NULL,
  `actor` VARCHAR(120) NOT NULL,
  `event_type` VARCHAR(24) NOT NULL,
  `review_reference` VARCHAR(2000) NULL,
  `rejection_reason` VARCHAR(2000) NULL,
  `profile_json` JSON NOT NULL,
  `registration_pdf` LONGBLOB NOT NULL,
  `authority_pdf` LONGBLOB NOT NULL,
  `recorded_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `company_applications` (
  `id` CHAR(36) NOT NULL,
  `applicant_username` VARCHAR(120) NOT NULL,
  `status` VARCHAR(24) NOT NULL DEFAULT 'PENDING_REVIEW',
  `profile_json` JSON NOT NULL,
  `registration_pdf` LONGBLOB NOT NULL,
  `authority_pdf` LONGBLOB NOT NULL,
  `submitted_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `reviewed_by` VARCHAR(120) NULL,
  `reviewed_at` DATETIME(6) NULL,
  `review_reference` VARCHAR(2000) NULL,
  `rejection_reason` VARCHAR(2000) NULL,
  `company_id` CHAR(36) NULL,
  CONSTRAINT `company_applications_status_check` CHECK ((((status) IN (('PENDING_REVIEW'), ('APPROVED'), ('REJECTED'))))),
  CONSTRAINT `company_applications_applicant_username_key` UNIQUE (`applicant_username`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `container_code` VARCHAR(50) NOT NULL,
  `container_type` VARCHAR(30) NOT NULL,
  `tare_weight_tons` DECIMAL(10,2) NOT NULL,
  `max_payload_tons` DECIMAL(10,2) NOT NULL,
  `is_reefer` BOOLEAN NOT NULL DEFAULT false,
  `status` VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `iso_type` VARCHAR(10) NULL DEFAULT '45R1',
  `owner_name` VARCHAR(100) NULL DEFAULT 'Tân Cảng Sài Gòn (SNP Logistics)',
  `cubic_capacity_m3` DECIMAL(8,2) NULL DEFAULT 67.9,
  `e_seal_number` VARCHAR(50) NULL,
  `e_seal_status` VARCHAR(30) NULL DEFAULT 'LOCKED_SECURE',
  `e_seal_integrity_pct` INT NULL DEFAULT 100,
  `telematics_model` VARCHAR(100) NULL DEFAULT 'Carrier DataCOLD 600 / Nexxiot Globehopper Edge 3',
  `supply_air_temp_c` DECIMAL(5,2) NULL DEFAULT '-18.4',
  `return_air_temp_c` DECIMAL(5,2) NULL DEFAULT '-17.9',
  `humidity_pct` DECIMAL(5,2) NULL DEFAULT 88.0,
  `shock_g` DECIMAL(5,2) NULL DEFAULT 0.24,
  `solar_power_watts` DECIMAL(5,2) NULL DEFAULT 42.0,
  `battery_pct` INT NULL DEFAULT 98,
  `last_latitude` DECIMAL(10,6) NULL,
  `last_longitude` DECIMAL(10,6) NULL,
  `last_location_name` VARCHAR(255) NULL,
  `progress_pct` DECIMAL(5,2) NULL DEFAULT 0.0,
  `speed_kmh` DECIMAL(5,2) NULL DEFAULT 0.0,
  `eta_minutes` INT NULL DEFAULT 0,
  `assigned_shipment_id` CHAR(36) NULL,
  `assigned_shipment_code` VARCHAR(50) NULL,
  `assigned_driver_id` CHAR(36) NULL,
  `driver_name` VARCHAR(100) NULL,
  `driver_phone` VARCHAR(20) NULL,
  `driver_license` VARCHAR(50) NULL,
  `driver_safety_score` DECIMAL(3,2) NULL DEFAULT 4.95,
  `assigned_vehicle_id` CHAR(36) NULL,
  `vehicle_license_plate` VARCHAR(30) NULL,
  `vehicle_type_label` VARCHAR(50) NULL,
  `origin_name` VARCHAR(255) NULL,
  `destination_name` VARCHAR(255) NULL,
  `completed_at` DATETIME(6) NULL,
  `epod_recipient` VARCHAR(100) NULL,
  `epod_signature` LONGTEXT NULL,
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `epod_notes` LONGTEXT NULL,
  `responsible_company_id` CHAR(36) NULL,
  `responsible_company_code` VARCHAR(50) NULL,
  `responsible_company_name` VARCHAR(200) NULL,
  `last_telemetry_received_at` DATETIME(6) NULL,
  `last_position_received_at` DATETIME(6) NULL,
  `last_location_name_at` DATETIME(6) NULL,
  `last_progress_at` DATETIME(6) NULL,
  `last_speed_at` DATETIME(6) NULL,
  `last_supply_air_temp_at` DATETIME(6) NULL,
  `last_return_air_temp_at` DATETIME(6) NULL,
  `last_reefer_set_point_at` DATETIME(6) NULL,
  `last_reefer_alarm_at` DATETIME(6) NULL,
  `last_humidity_at` DATETIME(6) NULL,
  `last_shock_at` DATETIME(6) NULL,
  `last_solar_power_at` DATETIME(6) NULL,
  `last_battery_at` DATETIME(6) NULL,
  `last_eta_at` DATETIME(6) NULL,
  `last_seal_at` DATETIME(6) NULL,
  `csc_approval_country` VARCHAR(100) NULL,
  `csc_approval_reference` VARCHAR(100) NULL,
  `csc_manufacture_date` DATE NULL,
  `csc_inspection_scheme` VARCHAR(30) NULL,
  `csc_acep_program_number` VARCHAR(100) NULL,
  `csc_next_examination_date` DATE NULL,
  `reefer_set_point_temp_c` DECIMAL(5,2) NULL,
  `reefer_temperature_alarm_status` VARCHAR(50) NULL,
  `last_position_observed_at` DATETIME(6) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`container_code`,''),COALESCE(`owner_name`,''),COALESCE(`responsible_company_code`,''),COALESCE(`responsible_company_name`,''),COALESCE(`assigned_shipment_code`,''),COALESCE(`driver_name`,''),COALESCE(`vehicle_license_plate`,''),COALESCE(`origin_name`,''),COALESCE(`destination_name`,''),COALESCE(`status`,'')))) STORED,
  CONSTRAINT `container_container_code_key` UNIQUE (`container_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_cargo_manifest_item` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `item_code` VARCHAR(50) NOT NULL,
  `container_code` VARCHAR(40) NOT NULL,
  `shipment_code` VARCHAR(50) NULL,
  `hub_code` VARCHAR(40) NOT NULL,
  `cargo_name` VARCHAR(220) NOT NULL,
  `cargo_category` VARCHAR(60) NOT NULL,
  `consignee_name` VARCHAR(180) NOT NULL,
  `consignee_phone` VARCHAR(40) NOT NULL,
  `delivery_address` VARCHAR(255) NOT NULL,
  `delivery_zone_name` VARCHAR(160) NOT NULL,
  `delivery_lat` DOUBLE NOT NULL,
  `delivery_lng` DOUBLE NOT NULL,
  `weight_kg` DOUBLE NOT NULL,
  `parcel_count` INT NOT NULL DEFAULT 1,
  `required_temp_c` DOUBLE NULL,
  `requires_cold_chain` BOOLEAN NOT NULL DEFAULT false,
  `sla_window` VARCHAR(80) NOT NULL,
  `dispatch_status` VARCHAR(40) NOT NULL DEFAULT 'IN_CONTAINER',
  `assigned_shipper_code` VARCHAR(40) NULL,
  `assigned_shipper_name` VARCHAR(150) NULL,
  `proximity_distance_km` DOUBLE NULL,
  `match_score` DOUBLE NULL,
  `dispatch_reason` VARCHAR(300) NULL,
  `assigned_at` DATETIME(6) NULL,
  `delivered_at` DATETIME(6) NULL,
  `recipient_pod_name` VARCHAR(150) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `sequence_no` INT NOT NULL DEFAULT 1,
  `sender_name` VARCHAR(180) NULL,
  `sender_phone` VARCHAR(40) NULL,
  `sender_address` VARCHAR(255) NULL,
  `proof_image_url` LONGTEXT NULL,
  `proof_image_caption` VARCHAR(255) NULL,
  `proof_uploaded_at` DATETIME(6) NULL,
  `tracking_history_json` LONGTEXT NULL,
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `arrived_at_stop` BOOLEAN NOT NULL DEFAULT false,
  `arrived_at` DATETIME(6) NULL,
  `handover_method` VARCHAR(50) NULL,
  `measured_temp_c` DOUBLE NULL,
  `ndr_count` INT NOT NULL DEFAULT 0,
  `ndr_reason` VARCHAR(300) NULL,
  `last_ndr_at` DATETIME(6) NULL,
  `cod_amount_vnd` BIGINT NOT NULL DEFAULT 0,
  `cod_status` VARCHAR(32) NOT NULL DEFAULT 'NONE',
  `delivery_attempt_count` INT NOT NULL DEFAULT 0,
  `max_delivery_attempts` INT NOT NULL DEFAULT 3,
  `call_attempts_count` INT NOT NULL DEFAULT 0,
  `last_called_at` DATETIME(6) NULL,
  `package_condition` VARCHAR(40) NOT NULL DEFAULT 'INTACT',
  `recipient_otp_code` VARCHAR(12) NULL,
  `pod_signature_note` VARCHAR(160) NULL,
  `exception_type` VARCHAR(32) NULL,
  `exception_evidence_url` LONGTEXT NULL,
  `returned_to_hub_at` DATETIME(6) NULL,
  `hub_return_received_by` VARCHAR(100) NULL,
  CONSTRAINT `container_cargo_manifest_item_item_code_key` UNIQUE (`item_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_control_round` (
  `id` CHAR(36) NOT NULL,
  `container_code` VARCHAR(50) NOT NULL,
  `round_number` INT NOT NULL,
  `started_at` DATETIME(6) NOT NULL,
  `started_by` VARCHAR(100) NOT NULL,
  `started_role` VARCHAR(40) NOT NULL,
  `initial_status` VARCHAR(30) NOT NULL,
  `completed_at` DATETIME(6) NULL,
  `shipment_code` VARCHAR(50) NULL,
  `epod_recipient` LONGTEXT NULL,
  `epod_signature` LONGTEXT NULL,
  `epod_at` DATETIME(6) NULL,
  `epod_notes` LONGTEXT NULL,
  CONSTRAINT `container_control_round_round_number_check` CHECK (((round_number > 0))),
  CONSTRAINT `container_control_round_container_code_round_number_key` UNIQUE (`container_code`,`round_number`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_control_stage` (
  `id` CHAR(36) NOT NULL,
  `round_id` CHAR(36) NOT NULL,
  `stage` VARCHAR(30) NOT NULL,
  `checked_keys` VARCHAR(500) NOT NULL,
  `completed_at` DATETIME(6) NOT NULL,
  `completed_by` VARCHAR(100) NOT NULL,
  `completed_role` VARCHAR(40) NOT NULL,
  `notes` LONGTEXT NULL,
  `evidence_json` LONGTEXT NULL,
  CONSTRAINT `container_control_stage_stage_check` CHECK ((((stage) IN (('PREPARATION'), ('DEPARTURE'), ('IN_TRANSIT'), ('HANDOVER'))))),
  CONSTRAINT `container_control_stage_round_id_stage_key` UNIQUE (`round_id`,`stage`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_device_connection` (
  `container_code` VARCHAR(50) NOT NULL,
  `device_id` VARCHAR(100) NOT NULL,
  `label` VARCHAR(100) NOT NULL,
  `key_hash` VARCHAR(64) NOT NULL,
  `enabled` BOOLEAN NOT NULL DEFAULT true,
  `configured_by` VARCHAR(100) NOT NULL,
  `configured_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `last_received_at` DATETIME(6) NULL,
  `last_observed_at` DATETIME(6) NULL,
  CONSTRAINT `container_device_connection_device_id_key` UNIQUE (`device_id`),
  PRIMARY KEY (`container_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_device_packet` (
  `event_id` CHAR(36) NOT NULL,
  `container_code` VARCHAR(50) NOT NULL,
  `device_id` VARCHAR(100) NOT NULL,
  `observed_at` DATETIME(6) NOT NULL,
  `received_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `trip_id` CHAR(36) NULL,
  `vehicle_id` CHAR(36) NULL,
  `payload` JSON NOT NULL,
  `forward_status` VARCHAR(30) NOT NULL,
  `attempts` INT NOT NULL DEFAULT 0,
  `last_attempt_at` DATETIME(6) NULL,
  `route_version_id` CHAR(36) NULL,
  PRIMARY KEY (`event_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_dispatch_note` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `container_code` VARCHAR(50) NOT NULL,
  `category` VARCHAR(30) NOT NULL,
  `content` VARCHAR(2000) NOT NULL,
  `created_by` VARCHAR(100) NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  CONSTRAINT `container_dispatch_note_category_check` CHECK ((((category) IN (('OPERATIONS'), ('DELAY'), ('DEVICE'), ('CARGO'), ('HANDOVER')))))
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_fuel_unit` (
  `container_id` CHAR(36) NOT NULL,
  `genset_code` VARCHAR(50) NOT NULL,
  `rfid_tag` VARCHAR(60) NULL,
  `preferred_fuel_code` VARCHAR(40) NOT NULL,
  `tank_capacity_liters` DECIMAL(8,2) NOT NULL,
  `current_fuel_pct` DECIMAL(5,2) NOT NULL DEFAULT 100,
  `rated_liters_per_hour` DECIMAL(6,2) NOT NULL,
  `min_quality_level` INT NOT NULL DEFAULT 5,
  `max_sulfur_ppm` INT NOT NULL DEFAULT 10,
  `updated_by` VARCHAR(120) NOT NULL DEFAULT 'system',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `container_fuel_unit_min_quality_level_check` CHECK ((((min_quality_level >= 2) AND (min_quality_level <= 5)))),
  CONSTRAINT `container_fuel_unit_genset_code_key` UNIQUE (`genset_code`),
  CONSTRAINT `container_fuel_unit_current_fuel_pct_check` CHECK ((((current_fuel_pct >= (0)) AND (current_fuel_pct <= (100))))),
  CONSTRAINT `container_fuel_unit_max_sulfur_ppm_check` CHECK (((max_sulfur_ppm >= 0))),
  PRIMARY KEY (`container_id`),
  CONSTRAINT `container_fuel_unit_rfid_tag_key` UNIQUE (`rfid_tag`),
  CONSTRAINT `container_fuel_unit_rated_liters_per_hour_check` CHECK (((rated_liters_per_hour > (0)))),
  CONSTRAINT `container_fuel_unit_tank_capacity_liters_check` CHECK (((tank_capacity_liters > (0))))
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_safety_inspection` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `container_id` CHAR(36) NOT NULL,
  `container_code` VARCHAR(50) NOT NULL,
  `container_type` VARCHAR(30) NOT NULL,
  `control_round_id` CHAR(36) NULL,
  `round_number` INT NOT NULL DEFAULT 0,
  `template_version` VARCHAR(20) NOT NULL,
  `status` VARCHAR(20) NOT NULL,
  `failed_items_count` INT NOT NULL DEFAULT 0,
  `inspected_by` VARCHAR(120) NOT NULL,
  `inspector_role` VARCHAR(40) NOT NULL,
  `inspected_at` DATETIME(6) NULL DEFAULT CURRENT_TIMESTAMP(6),
  `checklist_json` JSON NOT NULL,
  `summary_notes` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `inspection_number` INT NOT NULL DEFAULT 0,
  `checked_items_count` INT NOT NULL DEFAULT 0,
  `total_items_count` INT NOT NULL DEFAULT 0,
  `revision` BIGINT NOT NULL DEFAULT 0,
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `container_inspection_counts` CHECK ((((checked_items_count >= 0) AND (total_items_count > 0) AND (checked_items_count <= total_items_count)))),
  CONSTRAINT `container_safety_inspection_failed_items_count_check` CHECK (((failed_items_count >= 0))),
  CONSTRAINT `container_safety_inspection_round_number_check` CHECK (((round_number >= 0))),
  CONSTRAINT `container_safety_inspection_status_check` CHECK ((((status) IN (('DRAFT'), ('PASSED'), ('BLOCKED'))))),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `container_transport_departure` (
  `round_id` CHAR(36) NOT NULL,
  `container_id` CHAR(36) NOT NULL,
  `shipment_id` CHAR(36) NOT NULL,
  `driver_id` CHAR(36) NOT NULL,
  `vehicle_id` CHAR(36) NOT NULL,
  `departed_at` DATETIME(6) NOT NULL,
  `cargo` JSON NOT NULL,
  PRIMARY KEY (`round_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `contract_mail_inbox` (
  `id` CHAR(36) NOT NULL,
  `payload_json` JSON NOT NULL,
  `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  `attempts` INT NOT NULL DEFAULT 0,
  `next_attempt_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `processing_started_at` DATETIME(6) NULL,
  `last_error` VARCHAR(500) NULL,
  `provider_message_id` VARCHAR(255) NULL,
  `sent_at` DATETIME(6) NULL,
  `traceparent` VARCHAR(55) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `contract_mail_outbox` (
  `id` CHAR(36) NOT NULL,
  `contract_number` VARCHAR(48) NOT NULL,
  `recipient_email` VARCHAR(255) NOT NULL,
  `document_snapshot` LONGTEXT NOT NULL,
  `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  `attempts` INT NOT NULL DEFAULT 0,
  `next_attempt_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `last_error` VARCHAR(500) NULL,
  `traceparent` VARCHAR(55) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `contract_review` (
  `contract_number` VARCHAR(48) NOT NULL,
  `status` VARCHAR(32) NOT NULL DEFAULT 'INVITED',
  `invited_by` VARCHAR(120) NOT NULL,
  `recipient_email` VARCHAR(255) NOT NULL,
  `document_snapshot` LONGTEXT NOT NULL,
  `issued_pdf` LONGBLOB NULL,
  `document_sha256` VARCHAR(64) NOT NULL,
  `submitted_by` VARCHAR(120) NULL,
  `representative_name` VARCHAR(200) NULL,
  `authority_reference` VARCHAR(500) NULL,
  `signed_pdf` LONGBLOB NULL,
  `signed_pdf_sha256` VARCHAR(64) NULL,
  `authority_pdf` LONGBLOB NULL,
  `submitted_at` DATETIME(6) NULL,
  `reviewed_by` VARCHAR(120) NULL,
  `reviewed_at` DATETIME(6) NULL,
  `review_evidence` VARCHAR(2000) NULL,
  `rejection_reason` VARCHAR(2000) NULL,
  `document_text_check` VARCHAR(32) NULL,
  `digital_signature_present` BOOLEAN NULL,
  `submitted_document_sha256` VARCHAR(64) NULL,
  `verification_method` VARCHAR(48) NULL,
  CONSTRAINT `contract_review_status_check` CHECK ((((status) IN (('INVITED'), ('PENDING_REVIEW'), ('APPROVED'), ('REJECTED'))))),
  CONSTRAINT `contract_review_verification_method` CHECK ((((verification_method IS NULL) OR ((verification_method) = 'MANUAL_INDEPENDENT_REVIEW')))),
  PRIMARY KEY (`contract_number`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `contract_review_history` (
  `id` CHAR(36) NOT NULL,
  `contract_number` VARCHAR(48) NOT NULL,
  `event_type` VARCHAR(32) NOT NULL,
  `actor` VARCHAR(120) NOT NULL,
  `metadata` JSON NOT NULL,
  `signed_pdf` LONGBLOB NULL,
  `authority_pdf` LONGBLOB NULL,
  `occurred_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `contract_sla_events` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `contract_number` VARCHAR(48) NOT NULL,
  `shipment_code` VARCHAR(64) NULL,
  `event_type` VARCHAR(48) NOT NULL,
  `severity` VARCHAR(20) NOT NULL DEFAULT 'INFO',
  `penalty_amount_vnd` BIGINT NOT NULL DEFAULT 0,
  `recorded_by` VARCHAR(120) NOT NULL,
  `description` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `demerit_record` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `driver_id` CHAR(36) NOT NULL,
  `incident_id` CHAR(36) NULL,
  `points` INT NOT NULL DEFAULT 0,
  `violation_category` VARCHAR(50) NOT NULL,
  `status` VARCHAR(30) NOT NULL DEFAULT 'RECORDED',
  `reviewed_by` VARCHAR(100) NULL,
  `audit_decision` VARCHAR(50) NULL,
  `decision_notes` LONGTEXT NULL,
  `recorded_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `deviation_alert` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `trip_id` CHAR(36) NOT NULL,
  `severity` VARCHAR(20) NOT NULL,
  `deviation_distance_meters` DECIMAL(10,2) NOT NULL,
  `location_geom` GEOMETRY NOT NULL SRID 4326,
  `status` VARCHAR(30) NOT NULL DEFAULT 'OPEN',
  `detected_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `resolved_at` DATETIME(6) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `persistence_count` INT NULL DEFAULT 1,
  `duration_seconds` INT NULL DEFAULT 0,
  `threshold_version` VARCHAR(50) NULL DEFAULT 'v1.0',
  `route_version_id` CHAR(36) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `dispatch_order` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `dispatch_code` VARCHAR(50) NOT NULL,
  `shipment_id` CHAR(36) NOT NULL,
  `vehicle_id` CHAR(36) NOT NULL,
  `driver_id` CHAR(36) NOT NULL,
  `container_id` CHAR(36) NULL,
  `assigned_route_version_id` CHAR(36) NULL,
  `dispatched_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `dispatched_by` VARCHAR(100) NOT NULL DEFAULT 'DISPATCHER',
  `status` VARCHAR(30) NOT NULL DEFAULT 'ASSIGNED',
  `notes` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `trip_id` CHAR(36) NULL,
  CONSTRAINT `dispatch_order_dispatch_code_key` UNIQUE (`dispatch_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `document_email_retry_audit` (
  `id` CHAR(36) NOT NULL,
  `email_kind` VARCHAR(16) NOT NULL,
  `email_id` CHAR(36) NOT NULL,
  `actor` VARCHAR(120) NOT NULL,
  `evidence_reference` VARCHAR(2000) NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `document_email_retry_audit_email_kind_check` CHECK ((((email_kind) IN (('CONTRACT'), ('PAYMENT'))))),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `driver` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `driver_code` VARCHAR(50) NOT NULL,
  `full_name` VARCHAR(100) NOT NULL,
  `phone` VARCHAR(20) NULL,
  `license_number` VARCHAR(50) NULL,
  `status` VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `email` VARCHAR(120) NULL,
  `date_of_birth` VARCHAR(20) NULL,
  `national_id` VARCHAR(30) NULL,
  `hometown` VARCHAR(150) NULL,
  `avatar_url` VARCHAR(255) NULL,
  `license_class` VARCHAR(20) NOT NULL DEFAULT 'FC',
  `license_expiry_date` VARCHAR(20) NULL,
  `experience_years` INT NOT NULL DEFAULT 5,
  `verified` BOOLEAN NOT NULL DEFAULT true,
  `rating` DECIMAL(3,2) NOT NULL DEFAULT 4.95,
  `total_trips` INT NOT NULL DEFAULT 0,
  `on_time_rate` DECIMAL(5,2) NOT NULL DEFAULT 99.00,
  `eco_score` INT NOT NULL DEFAULT 95,
  `green_km_total` DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  `violations_count` INT NOT NULL DEFAULT 0,
  `hos_continuous_min` INT NOT NULL DEFAULT 0,
  `hos_daily_min` INT NOT NULL DEFAULT 0,
  `pre_trip_passed` BOOLEAN NOT NULL DEFAULT true,
  `pre_trip_time` VARCHAR(120) NULL,
  `assigned_vehicle_plate` VARCHAR(30) NULL,
  `assigned_vehicle_type` VARCHAR(120) NULL,
  `safety_certs_json` LONGTEXT NOT NULL DEFAULT ('["Eco-Driving GLEC v3","An Toàn Container"]'),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `account_username` VARCHAR(80) NULL,
  `license_issue_date` VARCHAR(20) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`driver_code`,''),COALESCE(`account_username`,''),COALESCE(`full_name`,''),COALESCE(`phone`,''),COALESCE(`email`,''),COALESCE(`license_class`,''),COALESCE(`license_number`,''),COALESCE(`assigned_vehicle_plate`,''),COALESCE(`status`,'')))) STORED,
  CONSTRAINT `driver_driver_code_key` UNIQUE (`driver_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `driver_dispatch_message` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `driver_id` CHAR(36) NOT NULL,
  `sender_name` VARCHAR(150) NOT NULL DEFAULT 'Điều phối B2B',
  `message_text` LONGTEXT NOT NULL,
  `channel` VARCHAR(30) NOT NULL DEFAULT 'CABIN_OS_SMS',
  `delivery_status` VARCHAR(40) NOT NULL DEFAULT 'SENT',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `sender_role` VARCHAR(30) NOT NULL DEFAULT 'CUSTOMER',
  `sender_username` VARCHAR(80) NULL,
  `container_code` VARCHAR(40) NULL,
  `shipment_code` VARCHAR(50) NULL,
  `message_type` VARCHAR(30) NOT NULL DEFAULT 'TEXT',
  `is_read` BOOLEAN NOT NULL DEFAULT false,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `driver_review` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `driver_id` CHAR(36) NOT NULL,
  `author_name` VARCHAR(150) NOT NULL,
  `shipment_code` VARCHAR(50) NULL,
  `rating` INT NOT NULL,
  `comment` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `driver_review_rating_check` CHECK ((((rating >= 1) AND (rating <= 5)))),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `driver_shift` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `driver_id` CHAR(36) NOT NULL,
  `vehicle_id` CHAR(36) NOT NULL,
  `shift_start` DATETIME(6) NOT NULL,
  `shift_end` DATETIME(6) NOT NULL,
  `actual_start` DATETIME(6) NULL,
  `actual_end` DATETIME(6) NULL,
  `status` VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
  `handover_notes` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `emergency_notification` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `notification_code` VARCHAR(60) NOT NULL,
  `event_type` VARCHAR(50) NOT NULL,
  `severity` VARCHAR(20) NOT NULL DEFAULT 'CRITICAL',
  `source_service` VARCHAR(50) NOT NULL DEFAULT 'incident-service',
  `target_role` VARCHAR(30) NOT NULL DEFAULT 'DISPATCHER',
  `recipient_id` CHAR(36) NULL,
  `trip_id` CHAR(36) NULL,
  `reference_id` CHAR(36) NULL,
  `title` VARCHAR(255) NOT NULL,
  `message` LONGTEXT NOT NULL,
  `latitude` DOUBLE NULL,
  `longitude` DOUBLE NULL,
  `metadata_json` JSON NULL DEFAULT ('{}'),
  `status` VARCHAR(30) NOT NULL DEFAULT 'UNREAD',
  `acknowledged_by` VARCHAR(100) NULL,
  `acknowledged_at` DATETIME(6) NULL,
  `action_notes` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `broadcast_type` VARCHAR(30) NOT NULL DEFAULT 'AUTOMATED',
  `sender_role` VARCHAR(30) NULL DEFAULT 'SYSTEM',
  `sender_username` VARCHAR(100) NULL DEFAULT 'system',
  `target_audience` VARCHAR(50) NULL DEFAULT 'DISPATCHER',
  `target_corridor` VARCHAR(100) NULL,
  `radius_meters` DOUBLE NULL,
  `action_directive` LONGTEXT NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`notification_code`,''),COALESCE(`event_type`,''),COALESCE(`severity`,''),COALESCE(`target_role`,''),COALESCE(`title`,''),COALESCE(`message`,''),COALESCE(`status`,'')))) STORED,
  CONSTRAINT `emergency_notification_notification_code_key` UNIQUE (`notification_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `emission_calculation` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `trip_id` CHAR(36) NOT NULL,
  `calculation_type` VARCHAR(30) NOT NULL,
  `calculation_method` VARCHAR(50) NOT NULL DEFAULT 'GLEC_V3',
  `total_co2e_kg` DECIMAL(12,4) NOT NULL,
  `cargo_payload_tons` DECIMAL(10,2) NOT NULL,
  `total_distance_km` DECIMAL(12,3) NOT NULL,
  `empty_running_distance_km` DECIMAL(12,3) NOT NULL DEFAULT 0,
  `details_json` JSON NULL,
  `calculated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `ttw_co2e_kg` DECIMAL(12,4) NULL,
  `wtt_co2e_kg` DECIMAL(12,4) NULL,
  `wtw_co2e_kg` DECIMAL(12,4) NULL,
  `data_quality_tier` VARCHAR(30) NULL DEFAULT 'TIER_1_PRIMARY',
  `factor_version` VARCHAR(50) NULL DEFAULT 'GLEC_v3.0',
  `calculation_status` VARCHAR(30) NULL DEFAULT 'CALCULATED',
  `blocked_reason` LONGTEXT NULL,
  `is_daf_applied` BOOLEAN NULL DEFAULT false,
  `version_number` INT NULL DEFAULT 1,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `emission_factor` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `factor_code` VARCHAR(50) NOT NULL,
  `fuel_type` VARCHAR(30) NOT NULL,
  `vehicle_category` VARCHAR(50) NOT NULL,
  `euro_standard` VARCHAR(20) NOT NULL,
  `empty_factor_kg_per_km` DECIMAL(10,6) NOT NULL,
  `full_factor_kg_per_km` DECIMAL(10,6) NOT NULL,
  `default_tonne_km_factor` DECIMAL(10,6) NOT NULL DEFAULT 0.080000,
  `source_reference` VARCHAR(100) NOT NULL DEFAULT 'GLEC_FRAMEWORK_V3',
  `is_active` BOOLEAN NOT NULL DEFAULT true,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `emission_factor_factor_code_key` UNIQUE (`factor_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `event_publication` (
  `id` CHAR(36) NOT NULL,
  `listener_id` VARCHAR(512) NOT NULL,
  `event_type` VARCHAR(512) NOT NULL,
  `serialized_event` LONGTEXT NOT NULL,
  `publication_date` DATETIME(6) NOT NULL,
  `completion_date` DATETIME(6) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `exception_resolution` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `incident_id` CHAR(36) NOT NULL,
  `reviewed_by` VARCHAR(100) NOT NULL,
  `decision` VARCHAR(50) NOT NULL,
  `review_notes` LONGTEXT NULL,
  `resolved_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `field_incident` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `incident_code` VARCHAR(50) NOT NULL,
  `trip_id` CHAR(36) NULL,
  `driver_id` CHAR(36) NOT NULL,
  `incident_type` VARCHAR(50) NOT NULL,
  `severity` VARCHAR(20) NOT NULL DEFAULT 'MODERATE',
  `incident_location` GEOMETRY NULL SRID 4326,
  `description` LONGTEXT NOT NULL,
  `evidence_urls` JSON NULL DEFAULT ('[]'),
  `status` VARCHAR(30) NOT NULL DEFAULT 'PENDING_REVIEW',
  `reported_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`incident_code`,''),COALESCE(`incident_type`,''),COALESCE(`severity`,''),COALESCE(`description`,''),COALESCE(`status`,'')))) STORED,
  CONSTRAINT `field_incident_incident_code_key` UNIQUE (`incident_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `financial_dead_letter` (
  `id` CHAR(36) NOT NULL,
  `source_service` VARCHAR(80) NOT NULL,
  `topic` VARCHAR(200) NOT NULL,
  `partition_id` INT NOT NULL,
  `record_offset` BIGINT NOT NULL,
  `trace_id` VARCHAR(32) NULL,
  `error_type` VARCHAR(160) NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  CONSTRAINT `financial_dead_letter_source_service_topic_partition_id_rec_key` UNIQUE (`source_service`,`topic`,`partition_id`,`record_offset`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `financial_operation_attempt` (
  `id` CHAR(36) NOT NULL,
  `service_name` VARCHAR(80) NOT NULL,
  `operation` VARCHAR(60) NOT NULL,
  `reference` VARCHAR(100) NULL,
  `trace_id` VARCHAR(32) NULL,
  `span_id` VARCHAR(16) NULL,
  `from_state` VARCHAR(40) NULL,
  `to_state` VARCHAR(40) NULL,
  `outcome` VARCHAR(30) NOT NULL DEFAULT 'STARTED',
  `error_type` VARCHAR(160) NULL,
  `started_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `completed_at` DATETIME(6) NULL,
  `duration_ms` DOUBLE NULL,
  CONSTRAINT `financial_operation_attempt_outcome_check` CHECK ((((outcome) IN ('STARTED', 'COMMITTED', 'ROLLED_BACK', 'REJECTED', 'DUPLICATE', 'COMPLETED', 'UNKNOWN')))),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `financial_transition` (
  `id` CHAR(36) NOT NULL,
  `attempt_id` CHAR(36) NOT NULL,
  `reference` VARCHAR(100) NOT NULL,
  `operation` VARCHAR(60) NOT NULL,
  `from_state` VARCHAR(40) NOT NULL,
  `to_state` VARCHAR(40) NOT NULL,
  `trace_id` VARCHAR(32) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  CONSTRAINT `financial_transition_attempt_id_reference_from_state_to_sta_key` UNIQUE (`attempt_id`,`reference`,`from_state`,`to_state`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `fuel_price_catalog` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `fuel_type` VARCHAR(30) NOT NULL,
  `display_name` VARCHAR(100) NOT NULL,
  `unit` VARCHAR(15) NOT NULL DEFAULT 'LITER',
  `unit_price_vnd` DECIMAL(12,2) NOT NULL,
  `ttw_kg_co2_per_unit` DECIMAL(10,4) NOT NULL,
  `wtt_kg_co2_per_unit` DECIMAL(10,4) NOT NULL,
  `wtw_kg_co2_per_unit` DECIMAL(10,4) NOT NULL,
  `empty_consumption_per_100km` DECIMAL(8,3) NOT NULL,
  `loaded_penalty_per_ton_100km` DECIMAL(8,3) NOT NULL,
  `is_active` BOOLEAN NOT NULL DEFAULT true,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `fuel_price_catalog_fuel_type_key` UNIQUE (`fuel_type`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `fuel_pump_transaction` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `transaction_ref` VARCHAR(80) NOT NULL,
  `station_id` CHAR(36) NULL,
  `nozzle_id` CHAR(36) NULL,
  `station_code` VARCHAR(50) NOT NULL,
  `nozzle_code` VARCHAR(30) NOT NULL,
  `asset_kind` VARCHAR(30) NOT NULL,
  `vehicle_id` CHAR(36) NULL,
  `container_id` CHAR(36) NULL,
  `asset_code` VARCHAR(60) NOT NULL,
  `fuel_code` VARCHAR(40) NOT NULL,
  `liters` DECIMAL(10,3) NOT NULL,
  `unit_price_vnd` DECIMAL(12,2) NOT NULL,
  `total_cost_vnd` DECIMAL(15,2) NOT NULL,
  `odometer_km` DECIMAL(12,2) NULL,
  `engine_hours` DECIMAL(10,2) NULL,
  `computed_rate` DECIMAL(9,3) NULL,
  `physical_co2_kg` DECIMAL(12,3) NOT NULL DEFAULT 0,
  `fossil_co2_kg` DECIMAL(12,3) NOT NULL DEFAULT 0,
  `biogenic_co2_kg` DECIMAL(12,3) NOT NULL DEFAULT 0,
  `validation_status` VARCHAR(30) NOT NULL,
  `validation_reason` VARCHAR(500) NULL,
  `source_type` VARCHAR(30) NOT NULL,
  `invoice_ref` VARCHAR(80) NULL,
  `pumped_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `created_by` VARCHAR(120) NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `fuel_pump_transaction_unit_price_vnd_check` CHECK (((unit_price_vnd > (0)))),
  CONSTRAINT `fuel_pump_transaction_asset_kind_check` CHECK ((((asset_kind) IN (('VEHICLE'), ('CONTAINER_GENSET'))))),
  CONSTRAINT `fuel_pump_transaction_liters_check` CHECK (((liters > (0)))),
  CONSTRAINT `fuel_pump_transaction_source_type_check` CHECK ((((source_type) IN (('DEPOT_RFID'), ('FLEET_CARD'), ('E_INVOICE_SYNC'), ('MANUAL_IMPORT'))))),
  CONSTRAINT `fuel_pump_transaction_total_cost_vnd_check` CHECK (((total_cost_vnd >= (0)))),
  CONSTRAINT `fuel_pump_transaction_validation_status_check` CHECK ((((validation_status) IN (('AUTHORIZED'), ('BLOCKED_INCOMPATIBLE'), ('FLAGGED_ANOMALY'))))),
  PRIMARY KEY (`id`),
  CONSTRAINT `fuel_pump_transaction_transaction_ref_key` UNIQUE (`transaction_ref`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `fuel_station` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `station_code` VARCHAR(50) NOT NULL,
  `name` VARCHAR(160) NOT NULL,
  `station_type` VARCHAR(30) NOT NULL,
  `price_region` INT NOT NULL DEFAULT 1,
  `corridor_tag` VARCHAR(80) NULL,
  `address` VARCHAR(255) NULL,
  `latitude` DECIMAL(9,6) NULL,
  `longitude` DECIMAL(9,6) NULL,
  `active` BOOLEAN NOT NULL DEFAULT true,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `fuel_station_price_region_check` CHECK (((price_region IN (1, 2)))),
  CONSTRAINT `fuel_station_station_type_check` CHECK ((((station_type) IN (('INTERNAL_DEPOT'), ('PARTNER_PETROLIMEX'), ('PARTNER_OTHER'))))),
  PRIMARY KEY (`id`),
  CONSTRAINT `fuel_station_station_code_key` UNIQUE (`station_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `fuel_station_nozzle` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `station_id` CHAR(36) NOT NULL,
  `nozzle_code` VARCHAR(30) NOT NULL,
  `fuel_code` VARCHAR(40) NOT NULL,
  `tank_capacity_liters` DECIMAL(12,2) NOT NULL,
  `current_stock_liters` DECIMAL(12,2) NOT NULL,
  `unit_price_vnd` DECIMAL(12,2) NOT NULL,
  `active` BOOLEAN NOT NULL DEFAULT true,
  CONSTRAINT `fuel_station_nozzle_current_stock_liters_check` CHECK (((current_stock_liters >= (0)))),
  CONSTRAINT `fuel_station_nozzle_tank_capacity_liters_check` CHECK (((tank_capacity_liters > (0)))),
  CONSTRAINT `fuel_station_nozzle_unit_price_vnd_check` CHECK (((unit_price_vnd > (0)))),
  PRIMARY KEY (`id`),
  CONSTRAINT `fuel_station_nozzle_station_id_nozzle_code_key` UNIQUE (`station_id`,`nozzle_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `hub_local_shipper` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `shipper_code` VARCHAR(40) NOT NULL,
  `hub_code` VARCHAR(40) NOT NULL,
  `full_name` VARCHAR(150) NOT NULL,
  `phone` VARCHAR(40) NOT NULL,
  `vehicle_type` VARCHAR(60) NOT NULL,
  `vehicle_plate` VARCHAR(40) NOT NULL,
  `assigned_zone_name` VARCHAR(160) NOT NULL,
  `assigned_lat` DOUBLE NOT NULL,
  `assigned_lng` DOUBLE NOT NULL,
  `coverage_radius_km` DOUBLE NOT NULL DEFAULT 2.5,
  `current_lat` DOUBLE NOT NULL,
  `current_lng` DOUBLE NOT NULL,
  `cold_chain_capable` BOOLEAN NOT NULL DEFAULT false,
  `max_capacity_kg` DOUBLE NOT NULL DEFAULT 1500.0,
  `current_load_kg` DOUBLE NOT NULL DEFAULT 0.0,
  `active_item_count` INT NOT NULL DEFAULT 0,
  `shift_status` VARCHAR(40) NOT NULL DEFAULT 'AVAILABLE',
  `rating` DOUBLE NOT NULL DEFAULT 4.9,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `account_username` VARCHAR(80) NULL,
  `today_delivery_scope` VARCHAR(255) NULL,
  `assigned_code_range_from` VARCHAR(50) NULL,
  `assigned_code_range_to` VARCHAR(50) NULL,
  `cccd_masked` VARCHAR(24) NULL,
  `cccd_issued_by` VARCHAR(140) NULL DEFAULT 'Cục CSQLHC về TTXH',
  `cccd_issued_date` VARCHAR(20) NULL,
  `kyc_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING_REVIEW',
  `kyc_verified_at` DATETIME(6) NULL,
  `kyc_verified_by` VARCHAR(80) NULL,
  `kyc_note` VARCHAR(500) NULL,
  `permanent_address` VARCHAR(255) NULL,
  `emergency_contact_name` VARCHAR(120) NULL,
  `emergency_contact_phone` VARCHAR(40) NULL,
  `criminal_record_code` VARCHAR(60) NULL,
  `criminal_record_status` VARCHAR(30) NULL DEFAULT 'CLEAR',
  `health_check_expiry_date` VARCHAR(20) NULL,
  `driver_license_class` VARCHAR(16) NULL,
  `driver_license_masked` VARCHAR(32) NULL,
  `driver_license_expiry_date` VARCHAR(20) NULL,
  `cold_chain_certified` BOOLEAN NOT NULL DEFAULT false,
  `vehicle_registration_no` VARCHAR(40) NULL,
  `inspection_expiry_date` VARCHAR(20) NULL,
  `insurance_expiry_date` VARCHAR(20) NULL,
  `gps_device_code` VARCHAR(40) NULL,
  `on_time_rate_pct` DOUBLE NOT NULL DEFAULT 98.0,
  `pod_compliance_pct` DOUBLE NOT NULL DEFAULT 100.0,
  `completed_orders_month` INT NOT NULL DEFAULT 0,
  `cod_limit_vnd` BIGINT NOT NULL DEFAULT 20000000,
  `avatar_url` LONGTEXT NULL,
  `last_telemetry_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `shift_checked_in_at` DATETIME(6) NULL DEFAULT (CURRENT_TIMESTAMP(6) - INTERVAL 95 MINUTE),
  `shift_ended_at` DATETIME(6) NULL,
  `cod_holding_vnd` BIGINT NOT NULL DEFAULT 0,
  `cod_collected_qr_today_vnd` BIGINT NOT NULL DEFAULT 0,
  `cod_remitted_today_vnd` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `hub_local_shipper_shipper_code_key` UNIQUE (`shipper_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `hub_shipper_cod_remittance` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `receipt_code` VARCHAR(50) NOT NULL,
  `hub_code` VARCHAR(40) NOT NULL,
  `shipper_code` VARCHAR(40) NOT NULL,
  `shipper_name` VARCHAR(150) NOT NULL,
  `remitted_amount_vnd` BIGINT NOT NULL,
  `payment_channel` VARCHAR(40) NOT NULL DEFAULT 'HUB_CASHIER',
  `cashier_confirmed_by` VARCHAR(100) NULL,
  `item_codes_csv` LONGTEXT NULL,
  `note` VARCHAR(300) NULL,
  `remitted_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  CONSTRAINT `hub_shipper_cod_remittance_receipt_code_key` UNIQUE (`receipt_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `hub_shipper_policy` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `hub_code` VARCHAR(40) NOT NULL,
  `policy_code` VARCHAR(60) NOT NULL,
  `policy_title` VARCHAR(200) NOT NULL,
  `data_isolation_rule` VARCHAR(300) NOT NULL,
  `photo_pod_rule` VARCHAR(300) NOT NULL,
  `temperature_sla_rule` VARCHAR(300) NOT NULL,
  `cod_and_pricing_rule` VARCHAR(300) NOT NULL,
  `max_daily_radius_km` DOUBLE NOT NULL DEFAULT 3.0,
  `sla_delivery_minutes` INT NOT NULL DEFAULT 120,
  `require_photo_pod` BOOLEAN NOT NULL DEFAULT true,
  `require_recipient_signature` BOOLEAN NOT NULL DEFAULT true,
  `hide_b2b_contract_value` BOOLEAN NOT NULL DEFAULT true,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `hub_shipper_policy_hub_code_key` UNIQUE (`hub_code`),
  PRIMARY KEY (`id`),
  CONSTRAINT `hub_shipper_policy_policy_code_key` UNIQUE (`policy_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `hub_shipper_shift_settlement` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `settlement_code` VARCHAR(50) NOT NULL,
  `hub_code` VARCHAR(40) NOT NULL,
  `shipper_code` VARCHAR(40) NOT NULL,
  `shipper_name` VARCHAR(150) NOT NULL,
  `shift_date` VARCHAR(20) NOT NULL,
  `delivered_pod_count` INT NOT NULL DEFAULT 0,
  `total_stops_count` INT NOT NULL DEFAULT 0,
  `base_fee_vnd` BIGINT NOT NULL DEFAULT 0,
  `weight_surcharge_vnd` BIGINT NOT NULL DEFAULT 0,
  `cold_chain_bonus_vnd` BIGINT NOT NULL DEFAULT 0,
  `sla_gem_bonus_vnd` BIGINT NOT NULL DEFAULT 0,
  `total_earned_vnd` BIGINT NOT NULL DEFAULT 0,
  `settlement_status` VARCHAR(30) NOT NULL DEFAULT 'SETTLED',
  `settled_by` VARCHAR(80) NULL,
  `note` VARCHAR(400) NULL,
  `settled_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  CONSTRAINT `hub_shipper_shift_settlement_settlement_code_key` UNIQUE (`settlement_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `hub_task_range_assignment` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `batch_code` VARCHAR(60) NOT NULL,
  `hub_code` VARCHAR(40) NOT NULL,
  `shipper_code` VARCHAR(40) NOT NULL,
  `shipper_name` VARCHAR(150) NOT NULL,
  `from_item_code` VARCHAR(50) NOT NULL,
  `to_item_code` VARCHAR(50) NOT NULL,
  `total_items` INT NOT NULL DEFAULT 1,
  `total_weight_kg` DOUBLE NOT NULL DEFAULT 0.0,
  `assigned_zone_scope` VARCHAR(255) NOT NULL,
  `batch_status` VARCHAR(40) NOT NULL DEFAULT 'ACTIVE_IN_SHIFT',
  `assigned_by` VARCHAR(100) NOT NULL DEFAULT 'HUB_AUTO_DISPATCHER',
  `assigned_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `hub_task_range_assignment_batch_code_key` UNIQUE (`batch_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `invalidated_tokens` (
  `id` VARCHAR(255) NOT NULL,
  `expiry_time` DATETIME(6) NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `username` VARCHAR(50) NULL,
  `reason` VARCHAR(80) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `job_applications` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `application_code` VARCHAR(40) NOT NULL,
  `lookup_pin` VARCHAR(20) NOT NULL,
  `full_name` VARCHAR(120) NOT NULL,
  `email` VARCHAR(100) NOT NULL,
  `phone` VARCHAR(30) NOT NULL,
  `national_id` VARCHAR(30) NOT NULL,
  `applied_role_code` VARCHAR(40) NOT NULL,
  `preferred_branch_id` CHAR(36) NULL,
  `preferred_branch_code` VARCHAR(40) NULL,
  `preferred_hub_code` VARCHAR(50) NULL,
  `experience_years` INT NOT NULL DEFAULT 0,
  `expected_salary_vnd` BIGINT NOT NULL DEFAULT 18000000,
  `resume_summary` LONGTEXT NULL,
  `license_number` VARCHAR(50) NULL,
  `license_class` VARCHAR(20) NULL,
  `license_expiry_date` DATE NULL,
  `health_check_declared` BOOLEAN NOT NULL DEFAULT false,
  `safety_training_declared` BOOLEAN NOT NULL DEFAULT false,
  `certification_code` VARCHAR(60) NULL,
  `certificate_expiry_date` DATE NULL,
  `issuing_authority` VARCHAR(140) NULL,
  `inspection_scope` VARCHAR(160) NULL,
  `application_status` VARCHAR(40) NOT NULL DEFAULT 'SUBMITTED',
  `screening_notes` LONGTEXT NULL,
  `interview_scheduled_at` VARCHAR(40) NULL,
  `interview_score` INT NULL,
  `drive_test_passed` BOOLEAN NOT NULL DEFAULT false,
  `reviewed_by` VARCHAR(60) NULL,
  `approved_by` VARCHAR(60) NULL,
  `approved_at` DATETIME(6) NULL,
  `rejection_reason` LONGTEXT NULL,
  `created_staff_id` CHAR(36) NULL,
  `created_user_id` CHAR(36) NULL,
  `created_username` VARCHAR(50) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `date_of_birth` DATE NULL,
  `license_issue_date` DATE NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`application_code`,''),COALESCE(`full_name`,''),COALESCE(`email`,''),COALESCE(`phone`,''),COALESCE(`national_id`,''),COALESCE(`applied_role_code`,''),COALESCE(`application_status`,''),COALESCE(`preferred_branch_code`,'')))) STORED,
  CONSTRAINT `job_applications_application_code_key` UNIQUE (`application_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `local_distribution_hub` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `hub_code` VARCHAR(40) NOT NULL,
  `hub_name` VARCHAR(200) NOT NULL,
  `company_name` VARCHAR(200) NOT NULL,
  `external_system_name` VARCHAR(120) NOT NULL,
  `webhook_endpoint` VARCHAR(255) NOT NULL,
  `address` VARCHAR(255) NOT NULL,
  `district_zone` VARCHAR(120) NOT NULL,
  `center_lat` DOUBLE NOT NULL,
  `center_lng` DOUBLE NOT NULL,
  `coverage_radius_km` DOUBLE NOT NULL DEFAULT 8.0,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `local_distribution_hub_hub_code_key` UNIQUE (`hub_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `outbox_event` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `aggregate_type` VARCHAR(50) NOT NULL,
  `aggregate_id` CHAR(36) NOT NULL,
  `event_type` VARCHAR(60) NOT NULL,
  `kafka_topic` VARCHAR(100) NOT NULL,
  `payload_json` JSON NOT NULL DEFAULT ('{}'),
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  `retry_count` INT NOT NULL DEFAULT 0,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `published_at` DATETIME(6) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `payment_audit_logs` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `transaction_code` VARCHAR(48) NOT NULL,
  `event_type` VARCHAR(48) NOT NULL,
  `previous_status` VARCHAR(32) NULL,
  `new_status` VARCHAR(32) NOT NULL,
  `actor` VARCHAR(120) NOT NULL,
  `detail` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `payment_email_attempt` (
  `id` CHAR(36) NOT NULL,
  `event_id` CHAR(36) NOT NULL,
  `outcome` VARCHAR(32) NOT NULL,
  `provider_message_id` LONGTEXT NULL,
  `attempted_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `payment_email_inbox` (
  `event_id` CHAR(36) NOT NULL,
  `recipient_email` VARCHAR(254) NOT NULL,
  `subject` LONGTEXT NOT NULL,
  `snapshot_json` LONGTEXT NOT NULL,
  `snapshot_sha256` CHAR(64) NOT NULL,
  `html_content` LONGTEXT NOT NULL,
  `html_sha256` CHAR(64) NOT NULL,
  `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  `attempts` INT NOT NULL DEFAULT 0,
  `next_attempt_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `provider_message_id` LONGTEXT NULL,
  `last_error` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `accepted_at` DATETIME(6) NULL,
  `contract_number` VARCHAR(64) NULL,
  `transaction_code` VARCHAR(48) NULL,
  `contract_pdf_base64` LONGTEXT NULL,
  `contract_pdf_sha256` CHAR(64) NULL,
  `receipt_pdf_base64` LONGTEXT NULL,
  `receipt_pdf_sha256` CHAR(64) NULL,
  `processing_started_at` DATETIME(6) NULL,
  `status_callback_pending` BOOLEAN NOT NULL DEFAULT false,
  `traceparent` VARCHAR(55) NULL,
  `status_version` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`event_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `payment_evidence` (
  `id` CHAR(36) NOT NULL,
  `transaction_code` VARCHAR(48) NOT NULL,
  `owner_username` VARCHAR(100) NULL,
  `recipient_email` VARCHAR(254) NULL,
  `snapshot_json` LONGTEXT NOT NULL,
  `snapshot_sha256` CHAR(64) NOT NULL,
  `html_content` LONGTEXT NOT NULL,
  `html_sha256` CHAR(64) NOT NULL,
  `delivery_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  `attempts` INT NOT NULL DEFAULT 0,
  `next_attempt_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `last_error` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `contract_number` VARCHAR(64) NULL,
  `contract_pdf_base64` LONGTEXT NULL,
  `contract_pdf_sha256` CHAR(64) NULL,
  `receipt_pdf_base64` LONGTEXT NULL,
  `receipt_pdf_sha256` CHAR(64) NULL,
  `buyer_legal_name` VARCHAR(255) NULL,
  `buyer_tax_code` VARCHAR(32) NULL,
  `buyer_business_license` VARCHAR(64) NULL,
  `buyer_representative` VARCHAR(200) NULL,
  `buyer_address` LONGTEXT NULL,
  `kafka_topic` VARCHAR(100) NOT NULL DEFAULT 'ccadro.payment.evidence.v1',
  `kafka_published_at` DATETIME(6) NULL,
  `email_provider_status` VARCHAR(32) NULL,
  `email_provider_message_id` LONGTEXT NULL,
  `email_delivered_at` DATETIME(6) NULL,
  `email_status_version` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `payment_evidence_transaction_code_key` UNIQUE (`transaction_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `payment_transactions` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `transaction_code` VARCHAR(48) NOT NULL,
  `invoice_number` VARCHAR(48) NOT NULL,
  `shipment_code` VARCHAR(64) NOT NULL,
  `customer_id` VARCHAR(100) NOT NULL,
  `customer_name` VARCHAR(200) NULL,
  `created_by_username` VARCHAR(100) NULL,
  `origin_name` VARCHAR(200) NULL,
  `destination_name` VARCHAR(200) NULL,
  `container_code` VARCHAR(40) NULL,
  `vehicle_type` VARCHAR(140) NULL,
  `powertrain_type` VARCHAR(40) NULL DEFAULT 'EV',
  `payment_method` VARCHAR(40) NOT NULL,
  `currency` VARCHAR(10) NOT NULL DEFAULT 'VND',
  `base_freight_vnd` BIGINT NOT NULL,
  `green_esg_discount_vnd` BIGINT NOT NULL DEFAULT 0,
  `vat_amount_vnd` BIGINT NOT NULL DEFAULT 0,
  `total_amount_vnd` BIGINT NOT NULL,
  `co2_saved_kg` DOUBLE NULL DEFAULT 0,
  `payment_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  `gateway_provider` VARCHAR(80) NULL,
  `gateway_reference` VARCHAR(120) NULL,
  `qr_payload` LONGTEXT NULL,
  `bank_code` VARCHAR(32) NULL,
  `bank_account_no` VARCHAR(64) NULL,
  `card_last4` VARCHAR(8) NULL,
  `payer_name` VARCHAR(160) NULL,
  `notes` LONGTEXT NULL,
  `paid_at` DATETIME(6) NULL,
  `due_at` DATETIME(6) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `receipt_email` VARCHAR(254) NULL,
  `confirmation_source` VARCHAR(32) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`transaction_code`,''),COALESCE(`invoice_number`,''),COALESCE(`shipment_code`,''),COALESCE(`customer_id`,''),COALESCE(`customer_name`,''),COALESCE(`origin_name`,''),COALESCE(`destination_name`,''),COALESCE(`payment_status`,''),COALESCE(`payment_method`,'')))) STORED,
  CONSTRAINT `payment_transactions_base_freight_vnd_check` CHECK (((base_freight_vnd >= 0))),
  CONSTRAINT `payment_transactions_total_amount_vnd_check` CHECK (((total_amount_vnd >= 0))),
  CONSTRAINT `payment_transactions_invoice_number_key` UNIQUE (`invoice_number`),
  PRIMARY KEY (`id`),
  CONSTRAINT `payment_transactions_transaction_code_key` UNIQUE (`transaction_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `payos_orders` (
  `order_code` BIGINT NOT NULL AUTO_INCREMENT,
  `transaction_code` VARCHAR(48) NOT NULL,
  `shipment_code` VARCHAR(64) NOT NULL,
  `customer_id` VARCHAR(100) NOT NULL,
  `amount_vnd` BIGINT NOT NULL,
  `payment_link_id` VARCHAR(100) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT `payos_orders_amount_vnd_check` CHECK (((amount_vnd > 0))),
  CONSTRAINT `payos_orders_customer_id_shipment_code_key` UNIQUE (`customer_id`,`shipment_code`),
  PRIMARY KEY (`order_code`),
  CONSTRAINT `payos_orders_transaction_code_key` UNIQUE (`transaction_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC AUTO_INCREMENT=100000;

CREATE TABLE `permissions` (
  `name` VARCHAR(50) NOT NULL,
  `description` VARCHAR(255) NULL,
  PRIMARY KEY (`name`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `pre_trip_inspection` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `vehicle_id` CHAR(36) NOT NULL,
  `driver_id` CHAR(36) NOT NULL,
  `shipment_id` CHAR(36) NULL,
  `inspection_time` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `status` VARCHAR(20) NOT NULL DEFAULT 'PASSED',
  `checklist_json` JSON NOT NULL DEFAULT ('{}'),
  `critical_failures_count` INT NOT NULL DEFAULT 0,
  `remarks` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `proof_of_delivery` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `trip_id` CHAR(36) NOT NULL,
  `shipment_id` CHAR(36) NOT NULL,
  `recipient_name` VARCHAR(100) NOT NULL,
  `recipient_phone` VARCHAR(20) NULL,
  `delivery_time` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `signature_url` LONGTEXT NULL,
  `photo_evidence_url` LONGTEXT NULL,
  `actual_distance_km` DECIMAL(10,3) NOT NULL,
  `distance_source` VARCHAR(30) NOT NULL DEFAULT 'GPS_ACTUAL',
  `is_quality_approved` BOOLEAN NOT NULL DEFAULT true,
  `notes` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `reroute_proposal` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `trip_id` CHAR(36) NOT NULL,
  `trigger_reason` VARCHAR(50) NOT NULL,
  `original_remaining_distance_meters` DECIMAL(12,2) NOT NULL,
  `proposed_distance_meters` DECIMAL(12,2) NOT NULL,
  `benefit_ratio` DECIMAL(6,4) NOT NULL,
  `proposed_geometry` GEOMETRY NULL SRID 4326,
  `status` VARCHAR(30) NOT NULL DEFAULT 'PENDING_DISPATCHER',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `source_candidate_id` CHAR(36) NULL,
  `proposed_duration_seconds` DECIMAL(12,2) NULL,
  `routing_metadata_json` LONGTEXT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `role_permissions` (
  `role_name` VARCHAR(50) NOT NULL,
  `permission_name` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`role_name`,`permission_name`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `roles` (
  `name` VARCHAR(50) NOT NULL,
  `description` VARCHAR(255) NULL,
  `is_system_fixed` BOOLEAN NOT NULL DEFAULT true,
  PRIMARY KEY (`name`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `route_candidate` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `shipment_id` CHAR(36) NOT NULL,
  `candidate_name` VARCHAR(100) NOT NULL,
  `provider_name` VARCHAR(50) NOT NULL,
  `distance_meters` DECIMAL(12,2) NOT NULL,
  `duration_seconds` DECIMAL(12,2) NOT NULL,
  `estimated_fuel_liters` DECIMAL(10,2) NULL,
  `estimated_co2_kg` DECIMAL(10,2) NOT NULL,
  `composite_score` DECIMAL(6,4) NULL,
  `route_geometry` GEOMETRY NULL SRID 4326,
  `waypoints_json` JSON NULL,
  `is_selected` BOOLEAN NOT NULL DEFAULT false,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `risk_score` DECIMAL(5,4) NULL DEFAULT 0.0500,
  `metrics_breakdown_json` JSON NULL DEFAULT ('{}'),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `route_decision` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `shipment_id` CHAR(36) NOT NULL,
  `selected_candidate_id` CHAR(36) NOT NULL,
  `decision_type` VARCHAR(50) NOT NULL DEFAULT 'RECOMMENDED',
  `dispatcher_notes` LONGTEXT NULL,
  `decided_by` VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
  `decided_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `route_version` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `shipment_id` CHAR(36) NOT NULL,
  `version_number` INT NOT NULL DEFAULT 1,
  `route_geometry` GEOMETRY NULL SRID 4326,
  `total_distance_meters` DECIMAL(12,2) NOT NULL,
  `total_duration_seconds` DECIMAL(12,2) NOT NULL,
  `is_active` BOOLEAN NOT NULL DEFAULT true,
  `reason` VARCHAR(100) NOT NULL DEFAULT 'INITIAL_PLANNING',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `routing_metadata_json` LONGTEXT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_shipment_version` UNIQUE (`shipment_id`,`version_number`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `saga_state_log` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `saga_type` VARCHAR(50) NOT NULL DEFAULT 'TRIP_DISPATCH_SAGA_UC06',
  `shipment_id` CHAR(36) NOT NULL,
  `vehicle_id` CHAR(36) NOT NULL,
  `driver_id` CHAR(36) NOT NULL,
  `current_step` VARCHAR(50) NOT NULL,
  `saga_status` VARCHAR(30) NOT NULL,
  `failure_reason` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `shipment` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `shipment_code` VARCHAR(50) NOT NULL,
  `customer_id` VARCHAR(50) NOT NULL,
  `origin_name` VARCHAR(200) NOT NULL,
  `origin_address` LONGTEXT NULL,
  `origin_geom` GEOMETRY NOT NULL SRID 4326,
  `destination_name` VARCHAR(200) NOT NULL,
  `destination_address` LONGTEXT NULL,
  `destination_geom` GEOMETRY NOT NULL SRID 4326,
  `cargo_weight_tons` DECIMAL(10,2) NOT NULL,
  `cargo_volume_m3` DECIMAL(10,2) NULL,
  `required_delivery_time` DATETIME(6) NULL,
  `status` VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
  `assigned_vehicle_id` CHAR(36) NULL,
  `assigned_driver_id` CHAR(36) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `container_id` CHAR(36) NULL,
  `container_type_required` VARCHAR(30) NULL,
  `pickup_time_window_start` DATETIME(6) NULL,
  `pickup_time_window_end` DATETIME(6) NULL,
  `delivery_time_window_start` DATETIME(6) NULL,
  `delivery_time_window_end` DATETIME(6) NULL,
  `distance` VARCHAR(50) NULL,
  `distance_km` DECIMAL(10,2) NULL,
  `distance_unit` VARCHAR(10) NULL DEFAULT 'KM',
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`shipment_code`,''),COALESCE(`customer_id`,''),COALESCE(`origin_name`,''),COALESCE(`origin_address`,''),COALESCE(`destination_name`,''),COALESCE(`destination_address`,''),COALESCE(`status`,'')))) STORED,
  PRIMARY KEY (`id`),
  CONSTRAINT `shipment_shipment_code_key` UNIQUE (`shipment_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `staff_profiles` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `employee_code` VARCHAR(40) NOT NULL,
  `full_name` VARCHAR(120) NOT NULL,
  `username` VARCHAR(50) NULL,
  `email` VARCHAR(100) NOT NULL,
  `phone` VARCHAR(30) NULL,
  `role_code` VARCHAR(40) NOT NULL,
  `department` VARCHAR(120) NOT NULL,
  `job_title` VARCHAR(120) NOT NULL,
  `branch_id` CHAR(36) NULL,
  `branch_code` VARCHAR(40) NULL,
  `contract_type` VARCHAR(40) NOT NULL DEFAULT 'FULL_TIME',
  `shift_name` VARCHAR(40) NULL DEFAULT 'CA_HANH_CHINH',
  `base_salary_vnd` BIGINT NOT NULL DEFAULT 15000000,
  `hire_date` DATE NOT NULL DEFAULT (CURRENT_DATE),
  `status` VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
  `notes` LONGTEXT NULL,
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `national_id` VARCHAR(30) NULL,
  `staff_category` VARCHAR(30) NOT NULL DEFAULT 'OPS_DISPATCH',
  `verification_status` VARCHAR(30) NOT NULL DEFAULT 'PENDING_REVIEW',
  `verified_by` VARCHAR(60) NULL,
  `verified_at` DATETIME(6) NULL,
  `verification_notes` LONGTEXT NULL,
  `background_check_passed` BOOLEAN NOT NULL DEFAULT false,
  `license_number` VARCHAR(50) NULL,
  `license_class` VARCHAR(20) NULL,
  `license_expiry_date` DATE NULL,
  `health_check_passed` BOOLEAN NOT NULL DEFAULT false,
  `health_check_date` DATE NULL,
  `safety_training_certified` BOOLEAN NOT NULL DEFAULT false,
  `assigned_vehicle_plate` VARCHAR(30) NULL,
  `assigned_hub_code` VARCHAR(50) NULL,
  `demerit_points` INT NOT NULL DEFAULT 0,
  `certification_code` VARCHAR(60) NULL,
  `certificate_expiry_date` DATE NULL,
  `issuing_authority` VARCHAR(140) NULL,
  `inspection_scope` VARCHAR(160) NULL,
  `can_sign_off_compliance` BOOLEAN NOT NULL DEFAULT false,
  `date_of_birth` DATE NULL,
  `license_issue_date` DATE NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`employee_code`,''),COALESCE(`full_name`,''),COALESCE(`username`,''),COALESCE(`email`,''),COALESCE(`phone`,''),COALESCE(`role_code`,''),COALESCE(`branch_code`,''),COALESCE(`job_title`,''),COALESCE(`department`,''),COALESCE(`verification_status`,''),COALESCE(`status`,'')))) STORED,
  CONSTRAINT `staff_profiles_employee_code_key` UNIQUE (`employee_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `telemetry_event` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `trip_id` CHAR(36) NOT NULL,
  `vehicle_id` CHAR(36) NOT NULL,
  `timestamp` DATETIME(6) NOT NULL,
  `location_geom` GEOMETRY NOT NULL SRID 4326,
  `speed_kmh` DECIMAL(6,2) NULL,
  `heading_degrees` DECIMAL(5,2) NULL,
  `distance_from_route_meters` DECIMAL(10,2) NULL,
  `raw_payload` JSON NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `accuracy_meters` DECIMAL(8,2) NULL DEFAULT 5.0,
  `battery_percentage` DECIMAL(5,2) NULL,
  `is_offline_buffered` BOOLEAN NULL DEFAULT false,
  `quality_passed` BOOLEAN NULL DEFAULT true,
  `external_event_id` CHAR(36) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `third_party_shipper_handover` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `container_code` VARCHAR(40) NOT NULL,
  `shipment_code` VARCHAR(50) NULL,
  `destination_hub` VARCHAR(200) NOT NULL,
  `shipper_company` VARCHAR(200) NOT NULL,
  `external_system_name` VARCHAR(120) NOT NULL,
  `external_tracking_ref` VARCHAR(100) NOT NULL,
  `webhook_endpoint` VARCHAR(255) NOT NULL,
  `dock_gate` VARCHAR(80) NULL,
  `handover_status` VARCHAR(40) NOT NULL DEFAULT 'AWAITING_ARRIVAL',
  `epod_signed_by` VARCHAR(150) NULL,
  `epod_signature_hash` VARCHAR(120) NULL,
  `last_sync_status` VARCHAR(40) NOT NULL DEFAULT 'PENDING',
  `last_sync_payload` LONGTEXT NULL,
  `last_synced_at` DATETIME(6) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `hub_code` VARCHAR(40) NULL,
  `manifest_parcel_count` INT NOT NULL DEFAULT 0,
  `manifest_total_weight_kg` DOUBLE NOT NULL DEFAULT 0,
  `manifest_ingested` BOOLEAN NOT NULL DEFAULT false,
  `manifest_ingested_at` DATETIME(6) NULL,
  CONSTRAINT `third_party_shipper_handover_container_code_key` UNIQUE (`container_code`),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `trip` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `trip_code` VARCHAR(50) NOT NULL,
  `shipment_id` CHAR(36) NOT NULL,
  `vehicle_id` CHAR(36) NOT NULL,
  `driver_id` CHAR(36) NOT NULL,
  `active_route_version_id` CHAR(36) NULL,
  `start_time` DATETIME(6) NULL,
  `end_time` DATETIME(6) NULL,
  `status` VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
  `actual_distance_meters` DECIMAL(12,2) NOT NULL DEFAULT 0,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `arrived_at` DATETIME(6) NULL,
  `arrival_status` VARCHAR(30) NOT NULL DEFAULT 'AT_ORIGIN',
  `distance_to_destination_meters` DECIMAL(12,2) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`trip_code`,''),COALESCE(`shipment_id`,''),COALESCE(`vehicle_id`,''),COALESCE(`driver_id`,''),COALESCE(`status`,'')))) STORED,
  PRIMARY KEY (`id`),
  CONSTRAINT `trip_trip_code_key` UNIQUE (`trip_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `user_roles` (
  `user_id` CHAR(36) NOT NULL,
  `role_name` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`user_id`,`role_name`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `user_sessions` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `user_id` CHAR(36) NULL,
  `username` VARCHAR(50) NOT NULL,
  `family_id` CHAR(36) NOT NULL,
  `refresh_token_hash` VARCHAR(128) NOT NULL,
  `previous_refresh_token_hash` VARCHAR(128) NULL,
  `device_info` VARCHAR(255) NULL,
  `ip_address` VARCHAR(64) NULL,
  `issued_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `last_refreshed_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `expires_at` DATETIME(6) NOT NULL,
  `revoked` BOOLEAN NOT NULL DEFAULT false,
  `revoked_at` DATETIME(6) NULL,
  `revoke_reason` VARCHAR(120) NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `user_sessions_refresh_token_hash_key` UNIQUE (`refresh_token_hash`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `users` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `username` VARCHAR(50) NOT NULL,
  `password` VARCHAR(255) NOT NULL,
  `email` VARCHAR(100) NOT NULL,
  `first_name` VARCHAR(50) NULL,
  `last_name` VARCHAR(50) NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `assigned_hub_code` VARCHAR(40) NULL,
  `assigned_shipper_code` VARCHAR(40) NULL,
  `failed_login_attempts` INT NOT NULL DEFAULT 0,
  `locked_until` DATETIME(6) NULL,
  `last_login_at` DATETIME(6) NULL,
  `password_changed_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `phone_number` VARCHAR(30) NULL,
  `job_title` VARCHAR(100) NULL,
  `department` VARCHAR(150) NULL,
  `national_id` VARCHAR(40) NULL,
  `work_address` LONGTEXT NULL,
  `company_id` CHAR(36) NULL,
  `customer_id` VARCHAR(60) NULL,
  `company_name` VARCHAR(200) NULL,
  `tax_code` VARCHAR(40) NULL,
  `kyc_status` VARCHAR(30) NULL DEFAULT 'VERIFIED',
  `notes` LONGTEXT NULL,
  `must_change_password` BOOLEAN NOT NULL DEFAULT false,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`username`,''),COALESCE(`email`,''),COALESCE(`first_name`,''),COALESCE(`last_name`,''),COALESCE(`company_name`,''),COALESCE(`customer_id`,''),COALESCE(`phone_number`,''),COALESCE(`department`,''),COALESCE(`job_title`,''),COALESCE(`status`,'')))) STORED,
  CONSTRAINT `users_email_key` UNIQUE (`email`),
  PRIMARY KEY (`id`),
  CONSTRAINT `users_username_key` UNIQUE (`username`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `vehicle` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `vehicle_code` VARCHAR(50) NOT NULL,
  `plate_number` VARCHAR(20) NOT NULL,
  `fuel_type` VARCHAR(30) NOT NULL,
  `euro_standard` VARCHAR(20) NOT NULL,
  `max_payload_tons` DECIMAL(10,2) NOT NULL,
  `empty_weight_tons` DECIMAL(10,2) NOT NULL,
  `status` VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `is_deleted` BOOLEAN NOT NULL DEFAULT false,
  `deleted_at` DATETIME(6) NULL,
  `deleted_by` VARCHAR(60) NULL,
  `search_document` LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS (LOWER(CONCAT_WS(' ',COALESCE(`vehicle_code`,''),COALESCE(`plate_number`,''),COALESCE(`fuel_type`,''),COALESCE(`status`,'')))) STORED,
  PRIMARY KEY (`id`),
  CONSTRAINT `vehicle_vehicle_code_key` UNIQUE (`vehicle_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `vehicle_fuel_profile` (
  `vehicle_id` CHAR(36) NOT NULL,
  `selected_fuel_code` VARCHAR(40) NOT NULL,
  `consumption_per100km` DECIMAL(9,3) NOT NULL,
  `annual_km` DECIMAL(12,2) NULL,
  `min_ron` INT NULL,
  `max_ethanol_pct` INT NULL,
  `max_sulfur_ppm` INT NULL,
  `min_quality_level` INT NOT NULL,
  `compatibility_evidence` VARCHAR(1000) NOT NULL,
  `consumption_evidence` VARCHAR(1000) NOT NULL,
  `updated_by` VARCHAR(120) NOT NULL,
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `revision` BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT `vehicle_fuel_profile_annual_km_check` CHECK ((((annual_km >= (0)) AND (annual_km <= (1000000))))),
  CONSTRAINT `vehicle_fuel_profile_consumption_per100km_check` CHECK ((((consumption_per100km > (0)) AND (consumption_per100km <= (200))))),
  CONSTRAINT `vehicle_fuel_profile_min_quality_level_check` CHECK ((((min_quality_level >= 2) AND (min_quality_level <= 5)))),
  PRIMARY KEY (`vehicle_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE `vehicle_maintenance` (
  `id` CHAR(36) NOT NULL DEFAULT (UUID()),
  `vehicle_id` CHAR(36) NOT NULL,
  `maintenance_type` VARCHAR(30) NOT NULL,
  `scheduled_date` DATE NOT NULL,
  `completed_date` DATE NULL,
  `odometer_km` DECIMAL(12,2) NOT NULL DEFAULT 0,
  `status` VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
  `description` LONGTEXT NULL,
  `cost` DECIMAL(12,2) NULL,
  `performed_by` VARCHAR(100) NULL,
  `evidence_url` LONGTEXT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

ALTER TABLE `hub_accounts` ADD CONSTRAINT `hub_accounts_functional_role_fkey` FOREIGN KEY (functional_role) REFERENCES hub_functional_roles(role_code);

ALTER TABLE `hub_accounts` ADD CONSTRAINT `hub_accounts_user_id_fkey` FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE `business_email_retry_audit` ADD CONSTRAINT `business_email_retry_audit_email_id_fkey` FOREIGN KEY (email_id) REFERENCES business_email_inbox(id);

ALTER TABLE `carbon_benchmark_result` ADD CONSTRAINT `carbon_benchmark_result_benchmark_corridor_id_fkey` FOREIGN KEY (benchmark_corridor_id) REFERENCES carbon_benchmark(id);

ALTER TABLE `carbon_benchmark_result` ADD CONSTRAINT `carbon_benchmark_result_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id);

ALTER TABLE `carbon_benchmark_result` ADD CONSTRAINT `carbon_benchmark_result_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id) ON DELETE CASCADE;

ALTER TABLE `company_application_history` ADD CONSTRAINT `company_application_history_application_id_fkey` FOREIGN KEY (application_id) REFERENCES company_applications(id);

ALTER TABLE `company_applications` ADD CONSTRAINT `company_applications_applicant_username_fkey` FOREIGN KEY (applicant_username) REFERENCES users(username);

ALTER TABLE `company_applications` ADD CONSTRAINT `company_applications_company_id_fkey` FOREIGN KEY (company_id) REFERENCES companies(id);

ALTER TABLE `container_control_round` ADD CONSTRAINT `container_control_round_container_code_fkey` FOREIGN KEY (container_code) REFERENCES container(container_code);

ALTER TABLE `container_control_stage` ADD CONSTRAINT `container_control_stage_round_id_fkey` FOREIGN KEY (round_id) REFERENCES container_control_round(id);

ALTER TABLE `container_device_connection` ADD CONSTRAINT `container_device_connection_container_code_fkey` FOREIGN KEY (container_code) REFERENCES container(container_code);

ALTER TABLE `container_device_packet` ADD CONSTRAINT `container_device_packet_container_code_fkey` FOREIGN KEY (container_code) REFERENCES container(container_code);

ALTER TABLE `container_device_packet` ADD CONSTRAINT `container_device_packet_route_version_id_fkey` FOREIGN KEY (route_version_id) REFERENCES route_version(id);

ALTER TABLE `container_device_packet` ADD CONSTRAINT `container_device_packet_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id);

ALTER TABLE `container_device_packet` ADD CONSTRAINT `container_device_packet_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `container_dispatch_note` ADD CONSTRAINT `container_dispatch_note_container_code_fkey` FOREIGN KEY (container_code) REFERENCES container(container_code);

ALTER TABLE `container_fuel_unit` ADD CONSTRAINT `container_fuel_unit_container_id_fkey` FOREIGN KEY (container_id) REFERENCES container(id) ON DELETE CASCADE;

ALTER TABLE `container_safety_inspection` ADD CONSTRAINT `container_safety_inspection_container_code_fkey` FOREIGN KEY (container_code) REFERENCES container(container_code);

ALTER TABLE `container_safety_inspection` ADD CONSTRAINT `container_safety_inspection_container_id_fkey` FOREIGN KEY (container_id) REFERENCES container(id);

ALTER TABLE `container_safety_inspection` ADD CONSTRAINT `container_safety_inspection_control_round_id_fkey` FOREIGN KEY (control_round_id) REFERENCES container_control_round(id);

ALTER TABLE `container_transport_departure` ADD CONSTRAINT `container_transport_departure_container_id_fkey` FOREIGN KEY (container_id) REFERENCES container(id);

ALTER TABLE `container_transport_departure` ADD CONSTRAINT `container_transport_departure_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id);

ALTER TABLE `container_transport_departure` ADD CONSTRAINT `container_transport_departure_round_id_fkey` FOREIGN KEY (round_id) REFERENCES container_control_round(id);

ALTER TABLE `container_transport_departure` ADD CONSTRAINT `container_transport_departure_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id);

ALTER TABLE `container_transport_departure` ADD CONSTRAINT `container_transport_departure_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `contract_mail_outbox` ADD CONSTRAINT `contract_mail_outbox_contract_number_fkey` FOREIGN KEY (contract_number) REFERENCES b2b_contracts(contract_number);

ALTER TABLE `contract_review` ADD CONSTRAINT `contract_review_contract_number_fkey` FOREIGN KEY (contract_number) REFERENCES b2b_contracts(contract_number);

ALTER TABLE `contract_review_history` ADD CONSTRAINT `contract_review_history_contract_number_fkey` FOREIGN KEY (contract_number) REFERENCES b2b_contracts(contract_number);

ALTER TABLE `demerit_record` ADD CONSTRAINT `demerit_record_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id) ON DELETE CASCADE;

ALTER TABLE `demerit_record` ADD CONSTRAINT `demerit_record_incident_id_fkey` FOREIGN KEY (incident_id) REFERENCES field_incident(id);

ALTER TABLE `deviation_alert` ADD CONSTRAINT `deviation_alert_route_version_id_fkey` FOREIGN KEY (route_version_id) REFERENCES route_version(id);

ALTER TABLE `deviation_alert` ADD CONSTRAINT `deviation_alert_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id) ON DELETE CASCADE;

ALTER TABLE `dispatch_order` ADD CONSTRAINT `dispatch_order_assigned_route_version_id_fkey` FOREIGN KEY (assigned_route_version_id) REFERENCES route_version(id);

ALTER TABLE `dispatch_order` ADD CONSTRAINT `dispatch_order_container_id_fkey` FOREIGN KEY (container_id) REFERENCES container(id);

ALTER TABLE `dispatch_order` ADD CONSTRAINT `dispatch_order_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id);

ALTER TABLE `dispatch_order` ADD CONSTRAINT `dispatch_order_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id) ON DELETE CASCADE;

ALTER TABLE `dispatch_order` ADD CONSTRAINT `dispatch_order_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `driver_dispatch_message` ADD CONSTRAINT `driver_dispatch_message_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id) ON DELETE CASCADE;

ALTER TABLE `driver_review` ADD CONSTRAINT `driver_review_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id) ON DELETE CASCADE;

ALTER TABLE `driver_shift` ADD CONSTRAINT `driver_shift_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id) ON DELETE CASCADE;

ALTER TABLE `driver_shift` ADD CONSTRAINT `driver_shift_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `emission_calculation` ADD CONSTRAINT `emission_calculation_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id) ON DELETE CASCADE;

ALTER TABLE `exception_resolution` ADD CONSTRAINT `exception_resolution_incident_id_fkey` FOREIGN KEY (incident_id) REFERENCES field_incident(id) ON DELETE CASCADE;

ALTER TABLE `field_incident` ADD CONSTRAINT `field_incident_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id);

ALTER TABLE `field_incident` ADD CONSTRAINT `field_incident_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id) ON DELETE SET NULL;

ALTER TABLE `fuel_pump_transaction` ADD CONSTRAINT `fuel_pump_transaction_container_id_fkey` FOREIGN KEY (container_id) REFERENCES container(id) ON DELETE SET NULL;

ALTER TABLE `fuel_pump_transaction` ADD CONSTRAINT `fuel_pump_transaction_nozzle_id_fkey` FOREIGN KEY (nozzle_id) REFERENCES fuel_station_nozzle(id) ON DELETE SET NULL;

ALTER TABLE `fuel_pump_transaction` ADD CONSTRAINT `fuel_pump_transaction_station_id_fkey` FOREIGN KEY (station_id) REFERENCES fuel_station(id) ON DELETE SET NULL;

ALTER TABLE `fuel_pump_transaction` ADD CONSTRAINT `fuel_pump_transaction_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id) ON DELETE SET NULL;

ALTER TABLE `fuel_station_nozzle` ADD CONSTRAINT `fuel_station_nozzle_station_id_fkey` FOREIGN KEY (station_id) REFERENCES fuel_station(id) ON DELETE CASCADE;

ALTER TABLE `job_applications` ADD CONSTRAINT `job_applications_preferred_branch_id_fkey` FOREIGN KEY (preferred_branch_id) REFERENCES branches(id) ON DELETE SET NULL;

ALTER TABLE `payment_email_attempt` ADD CONSTRAINT `payment_email_attempt_event_id_fkey` FOREIGN KEY (event_id) REFERENCES payment_email_inbox(event_id);

ALTER TABLE `payment_evidence` ADD CONSTRAINT `payment_evidence_transaction_code_fkey` FOREIGN KEY (transaction_code) REFERENCES payment_transactions(transaction_code);

ALTER TABLE `payos_orders` ADD CONSTRAINT `payos_orders_transaction_code_fkey` FOREIGN KEY (transaction_code) REFERENCES payment_transactions(transaction_code);

ALTER TABLE `pre_trip_inspection` ADD CONSTRAINT `pre_trip_inspection_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id);

ALTER TABLE `pre_trip_inspection` ADD CONSTRAINT `pre_trip_inspection_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id);

ALTER TABLE `pre_trip_inspection` ADD CONSTRAINT `pre_trip_inspection_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id) ON DELETE CASCADE;

ALTER TABLE `proof_of_delivery` ADD CONSTRAINT `proof_of_delivery_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id);

ALTER TABLE `proof_of_delivery` ADD CONSTRAINT `proof_of_delivery_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id) ON DELETE CASCADE;

ALTER TABLE `reroute_proposal` ADD CONSTRAINT `reroute_proposal_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id) ON DELETE CASCADE;

ALTER TABLE `role_permissions` ADD CONSTRAINT `role_permissions_permission_name_fkey` FOREIGN KEY (permission_name) REFERENCES permissions(name) ON DELETE CASCADE;

ALTER TABLE `role_permissions` ADD CONSTRAINT `role_permissions_role_name_fkey` FOREIGN KEY (role_name) REFERENCES roles(name) ON DELETE CASCADE;

ALTER TABLE `route_candidate` ADD CONSTRAINT `route_candidate_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id) ON DELETE CASCADE;

ALTER TABLE `route_decision` ADD CONSTRAINT `route_decision_selected_candidate_id_fkey` FOREIGN KEY (selected_candidate_id) REFERENCES route_candidate(id);

ALTER TABLE `route_decision` ADD CONSTRAINT `route_decision_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id) ON DELETE CASCADE;

ALTER TABLE `route_version` ADD CONSTRAINT `route_version_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id) ON DELETE CASCADE;

ALTER TABLE `shipment` ADD CONSTRAINT `shipment_assigned_driver_id_fkey` FOREIGN KEY (assigned_driver_id) REFERENCES driver(id);

ALTER TABLE `shipment` ADD CONSTRAINT `shipment_assigned_vehicle_id_fkey` FOREIGN KEY (assigned_vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `shipment` ADD CONSTRAINT `shipment_container_id_fkey` FOREIGN KEY (container_id) REFERENCES container(id);

ALTER TABLE `staff_profiles` ADD CONSTRAINT `staff_profiles_branch_id_fkey` FOREIGN KEY (branch_id) REFERENCES branches(id) ON DELETE SET NULL;

ALTER TABLE `telemetry_event` ADD CONSTRAINT `telemetry_event_trip_id_fkey` FOREIGN KEY (trip_id) REFERENCES trip(id) ON DELETE CASCADE;

ALTER TABLE `telemetry_event` ADD CONSTRAINT `telemetry_event_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `trip` ADD CONSTRAINT `trip_active_route_version_id_fkey` FOREIGN KEY (active_route_version_id) REFERENCES route_version(id);

ALTER TABLE `trip` ADD CONSTRAINT `trip_driver_id_fkey` FOREIGN KEY (driver_id) REFERENCES driver(id);

ALTER TABLE `trip` ADD CONSTRAINT `trip_shipment_id_fkey` FOREIGN KEY (shipment_id) REFERENCES shipment(id);

ALTER TABLE `trip` ADD CONSTRAINT `trip_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `user_roles` ADD CONSTRAINT `user_roles_role_name_fkey` FOREIGN KEY (role_name) REFERENCES roles(name) ON DELETE CASCADE;

ALTER TABLE `user_roles` ADD CONSTRAINT `user_roles_user_id_fkey` FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE `user_sessions` ADD CONSTRAINT `user_sessions_user_id_fkey` FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE `users` ADD CONSTRAINT `users_company_id_fkey` FOREIGN KEY (company_id) REFERENCES companies(id);

ALTER TABLE `vehicle_fuel_profile` ADD CONSTRAINT `vehicle_fuel_profile_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id);

ALTER TABLE `vehicle_maintenance` ADD CONSTRAINT `vehicle_maintenance_vehicle_id_fkey` FOREIGN KEY (vehicle_id) REFERENCES vehicle(id) ON DELETE CASCADE;

CREATE INDEX `idx_hub_accounts_active` ON `hub_accounts` (`is_deleted`);

CREATE INDEX `idx_hub_accounts_hub` ON `hub_accounts` (`assigned_hub_code`);

CREATE INDEX `idx_hub_accounts_role` ON `hub_accounts` (`functional_role`);

CREATE INDEX `idx_hub_auth_audit_time` ON `hub_auth_audit_logs` (`created_at`);

CREATE INDEX `idx_hub_auth_audit_user` ON `hub_auth_audit_logs` (`username`);

CREATE INDEX `ix_hub_accounts_scope_page` ON `hub_accounts` (`assigned_hub_code`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_hub_audit_scope_page` ON `hub_auth_audit_logs` (`hub_code`,`created_at`,`id`);

CREATE INDEX `ix_hub_iam_hub_accounts_page` ON `hub_accounts` (`created_at`,`id`);

CREATE INDEX `ix_hub_iam_hub_auth_audit_logs_page` ON `hub_auth_audit_logs` (`created_at`,`id`);

CREATE INDEX `business_email_inbox_pending` ON `business_email_inbox` (`next_attempt_at`);

CREATE INDEX `business_email_outbox_pending` ON `business_email_outbox` (`next_attempt_at`);

CREATE INDEX `company_application_history_timeline` ON `company_application_history` (`application_id`,`recorded_at`);

CREATE INDEX `company_applications_pending` ON `company_applications` (`submitted_at`);

CREATE INDEX `contract_mail_pending` ON `contract_mail_outbox` (`next_attempt_at`);

CREATE INDEX `contract_review_history_timeline` ON `contract_review_history` (`contract_number`,`occurred_at`);

CREATE INDEX `document_email_retry_history` ON `document_email_retry_audit` (`email_kind`,`email_id`,`created_at`);

CREATE INDEX `idx_3pl_handover_status` ON `third_party_shipper_handover` (`handover_status`);

CREATE INDEX `idx_b2b_contracts_customer` ON `b2b_contracts` (`customer_id`);

CREATE INDEX `idx_b2b_contracts_shipment` ON `b2b_contracts` (`shipment_code`);

CREATE INDEX `idx_b2b_contracts_status` ON `b2b_contracts` (`contract_status`);

CREATE INDEX `idx_benchmark_corridor` ON `carbon_benchmark` (`origin_zone`,`destination_zone`);

CREATE INDEX `idx_benchmark_result_trip` ON `carbon_benchmark_result` (`trip_id`);

CREATE INDEX `idx_branches_is_deleted` ON `branches` (`is_deleted`);

CREATE INDEX `idx_branches_region` ON `branches` (`region`);

CREATE INDEX `idx_branches_status` ON `branches` (`status`);

CREATE INDEX `idx_candidate_shipment` ON `route_candidate` (`shipment_id`);

CREATE INDEX `idx_companies_code` ON `companies` (`company_code`);

CREATE INDEX `idx_companies_kyc` ON `companies` (`kyc_status`);

CREATE INDEX `idx_companies_tax_code` ON `companies` (`tax_code`);

CREATE INDEX `idx_container_active` ON `container` (`is_deleted`);

CREATE INDEX `idx_container_control_stage_round` ON `container_control_stage` (`round_id`);

CREATE INDEX `idx_container_dispatch_note_recent` ON `container_dispatch_note` (`container_code`,`created_at`);

CREATE INDEX `idx_container_driver` ON `container` (`assigned_driver_id`);

CREATE INDEX `idx_container_eseal` ON `container` (`e_seal_number`);

CREATE INDEX `idx_container_iso_type` ON `container` (`iso_type`);

CREATE INDEX `idx_container_responsible_company` ON `container` (`responsible_company_id`);

CREATE INDEX `idx_container_safety_round_latest` ON `container_safety_inspection` (`container_id`,`control_round_id`,`inspected_at`,`created_at`);

CREATE INDEX `idx_container_shipment` ON `container` (`assigned_shipment_id`);

CREATE INDEX `idx_container_status` ON `container` (`status`);

CREATE INDEX `idx_contract_active` ON `b2b_contracts` (`is_deleted`);

CREATE INDEX `idx_contract_sla_events_num` ON `contract_sla_events` (`contract_number`);

CREATE INDEX `idx_demerit_driver` ON `demerit_record` (`driver_id`);

CREATE INDEX `idx_demerit_status` ON `demerit_record` (`status`);

CREATE INDEX `idx_deviation_trip` ON `deviation_alert` (`trip_id`);

CREATE INDEX `idx_device_packet_forward` ON `container_device_packet` (`forward_status`,`received_at`);

CREATE INDEX `idx_device_packet_recent` ON `container_device_packet` (`container_code`,`received_at`);

CREATE INDEX `idx_dispatch_order_trip_id` ON `dispatch_order` (`trip_id`);

CREATE INDEX `idx_dispatch_shipment` ON `dispatch_order` (`shipment_id`);

CREATE INDEX `idx_dispatch_status` ON `dispatch_order` (`status`);

CREATE INDEX `idx_driver_account_username` ON `driver` (`account_username`);

CREATE INDEX `idx_driver_active` ON `driver` (`is_deleted`);

CREATE INDEX `idx_driver_dispatch_driver` ON `driver_dispatch_message` (`driver_id`);

CREATE INDEX `idx_driver_dispatch_msg_container` ON `driver_dispatch_message` (`container_code`);

CREATE INDEX `idx_driver_dispatch_msg_driver_created` ON `driver_dispatch_message` (`driver_id`,`created_at`);

CREATE INDEX `idx_driver_license_class` ON `driver` (`license_class`);

CREATE INDEX `idx_driver_phone` ON `driver` (`phone`);

CREATE INDEX `idx_driver_review_driver` ON `driver_review` (`driver_id`);

CREATE INDEX `idx_driver_status` ON `driver` (`status`);

CREATE INDEX `idx_emerg_notif_broadcast_type` ON `emergency_notification` (`broadcast_type`);

CREATE INDEX `idx_emerg_notif_created` ON `emergency_notification` (`created_at`);

CREATE INDEX `idx_emerg_notif_role` ON `emergency_notification` (`target_role`);

CREATE INDEX `idx_emerg_notif_sender_role` ON `emergency_notification` (`sender_role`);

CREATE INDEX `idx_emerg_notif_severity` ON `emergency_notification` (`severity`);

CREATE INDEX `idx_emerg_notif_status` ON `emergency_notification` (`status`);

CREATE INDEX `idx_emerg_notif_target_audience` ON `emergency_notification` (`target_audience`);

CREATE INDEX `idx_emerg_notif_trip` ON `emergency_notification` (`trip_id`);

CREATE INDEX `idx_emission_trip` ON `emission_calculation` (`trip_id`);

CREATE INDEX `idx_emission_type` ON `emission_calculation` (`calculation_type`);

CREATE INDEX `idx_event_pub_completion` ON `event_publication` (`completion_date`);

CREATE INDEX `idx_fuel_tx_asset` ON `fuel_pump_transaction` (`asset_kind`,`asset_code`);

CREATE INDEX `idx_fuel_tx_pumped_at` ON `fuel_pump_transaction` (`pumped_at`);

CREATE INDEX `idx_fuel_type` ON `fuel_price_catalog` (`fuel_type`);

CREATE INDEX `idx_hub_cod_remittance_shipper` ON `hub_shipper_cod_remittance` (`shipper_code`,`remitted_at`);

CREATE INDEX `idx_hub_shipper_hub_code` ON `hub_local_shipper` (`hub_code`);

CREATE INDEX `idx_hub_shipper_settlement_hub_date` ON `hub_shipper_shift_settlement` (`hub_code`,`shift_date`);

CREATE INDEX `idx_hub_shipper_settlement_shipper_date` ON `hub_shipper_shift_settlement` (`shipper_code`,`shift_date`);

CREATE INDEX `idx_incident_active` ON `field_incident` (`is_deleted`);

CREATE INDEX `idx_incident_driver` ON `field_incident` (`driver_id`);

CREATE INDEX `idx_incident_status` ON `field_incident` (`status`);

CREATE INDEX `idx_incident_trip` ON `field_incident` (`trip_id`);

CREATE INDEX `idx_inspection_driver` ON `pre_trip_inspection` (`driver_id`);

CREATE INDEX `idx_inspection_vehicle` ON `pre_trip_inspection` (`vehicle_id`);

CREATE INDEX `idx_invalidated_tokens_expiry` ON `invalidated_tokens` (`expiry_time`);

ALTER TABLE `job_applications` ADD COLUMN `_ix_256` VARCHAR(512) GENERATED ALWAYS AS (LOWER(email)) STORED;

CREATE INDEX `idx_job_app_email` ON `job_applications` (`_ix_256`);

CREATE INDEX `idx_job_app_national_id` ON `job_applications` (`national_id`);

CREATE INDEX `idx_job_app_role` ON `job_applications` (`applied_role_code`);

CREATE INDEX `idx_job_app_status` ON `job_applications` (`application_status`);

CREATE INDEX `idx_maintenance_status` ON `vehicle_maintenance` (`status`);

CREATE INDEX `idx_maintenance_vehicle` ON `vehicle_maintenance` (`vehicle_id`);

CREATE INDEX `idx_manifest_active` ON `container_cargo_manifest_item` (`is_deleted`);

CREATE INDEX `idx_manifest_item_container` ON `container_cargo_manifest_item` (`container_code`);

CREATE INDEX `idx_manifest_item_hub` ON `container_cargo_manifest_item` (`hub_code`);

CREATE INDEX `idx_manifest_item_shipper` ON `container_cargo_manifest_item` (`assigned_shipper_code`);

CREATE INDEX `idx_outbox_aggregate` ON `outbox_event` (`aggregate_type`,`aggregate_id`);

CREATE INDEX `idx_outbox_payment_pending` ON `outbox_event` (`created_at`);

CREATE INDEX `idx_outbox_pending` ON `outbox_event` (`created_at`);

CREATE INDEX `idx_payment_active` ON `payment_transactions` (`is_deleted`);

CREATE INDEX `idx_payment_audit_tx_code` ON `payment_audit_logs` (`transaction_code`);

CREATE INDEX `idx_payment_tx_customer` ON `payment_transactions` (`customer_id`);

CREATE INDEX `idx_payment_tx_shipment` ON `payment_transactions` (`shipment_code`);

CREATE INDEX `idx_payment_tx_status` ON `payment_transactions` (`payment_status`);

CREATE INDEX `idx_pod_trip` ON `proof_of_delivery` (`trip_id`);

CREATE INDEX `idx_pre_trip_dispatch` ON `pre_trip_inspection` (`shipment_id`,`vehicle_id`,`driver_id`,`inspection_time`);

CREATE INDEX `idx_reroute_trip` ON `reroute_proposal` (`trip_id`);

CREATE INDEX `idx_resolution_incident` ON `exception_resolution` (`incident_id`);

CREATE INDEX `idx_route_version_shipment` ON `route_version` (`shipment_id`);

CREATE INDEX `idx_saga_shipment` ON `saga_state_log` (`shipment_id`);

CREATE INDEX `idx_saga_status` ON `saga_state_log` (`saga_status`);

CREATE INDEX `idx_shift_driver` ON `driver_shift` (`driver_id`);

CREATE INDEX `idx_shift_vehicle` ON `driver_shift` (`vehicle_id`);

CREATE INDEX `idx_shipment_active` ON `shipment` (`is_deleted`);

CREATE INDEX `idx_shipment_active_created_at` ON `shipment` (`created_at`);

CREATE INDEX `idx_shipment_customer_active_created_at` ON `shipment` (`customer_id`,`created_at`);

CREATE SPATIAL INDEX `idx_shipment_dest_geom` ON `shipment` (`destination_geom`);

CREATE SPATIAL INDEX `idx_shipment_origin_geom` ON `shipment` (`origin_geom`);

CREATE INDEX `idx_shipment_status` ON `shipment` (`status`);

CREATE INDEX `idx_staff_branch_id` ON `staff_profiles` (`branch_id`);

CREATE INDEX `idx_staff_category` ON `staff_profiles` (`staff_category`);

ALTER TABLE `staff_profiles` ADD COLUMN `_ix_292` VARCHAR(512) GENERATED ALWAYS AS (LOWER(username)) STORED;

CREATE INDEX `idx_staff_dispatch_username` ON `staff_profiles` (`_ix_292`);

CREATE INDEX `idx_staff_is_deleted` ON `staff_profiles` (`is_deleted`);

CREATE INDEX `idx_staff_role_code` ON `staff_profiles` (`role_code`);

CREATE INDEX `idx_staff_verification_status` ON `staff_profiles` (`verification_status`);

CREATE INDEX `idx_task_range_hub` ON `hub_task_range_assignment` (`hub_code`);

CREATE INDEX `idx_task_range_shipper` ON `hub_task_range_assignment` (`shipper_code`);

ALTER TABLE `telemetry_event` ADD COLUMN `_uq_299` TINYINT GENERATED ALWAYS AS (CASE WHEN (external_event_id IS NOT NULL) THEN 1 ELSE NULL END) STORED;

CREATE UNIQUE INDEX `idx_telemetry_external_event` ON `telemetry_event` (`external_event_id`,`_uq_299`);

CREATE INDEX `idx_telemetry_time` ON `telemetry_event` (`timestamp`);

CREATE INDEX `idx_telemetry_trip` ON `telemetry_event` (`trip_id`);

CREATE INDEX `idx_transport_departure_container` ON `container_transport_departure` (`container_id`);

CREATE INDEX `idx_transport_departure_driver` ON `container_transport_departure` (`driver_id`);

CREATE INDEX `idx_transport_dispatch_container` ON `dispatch_order` (`container_id`);

CREATE INDEX `idx_transport_manifest_pair` ON `container_cargo_manifest_item` (`container_code`,`shipment_code`);

CREATE INDEX `idx_transport_shipment_container` ON `shipment` (`container_id`);

CREATE INDEX `idx_transport_trip_driver` ON `trip` (`driver_id`);

CREATE INDEX `idx_trip_active` ON `trip` (`is_deleted`);

CREATE INDEX `idx_user_sessions_expires_at` ON `user_sessions` (`expires_at`);

CREATE INDEX `idx_user_sessions_family` ON `user_sessions` (`family_id`);

CREATE INDEX `idx_user_sessions_prev_hash` ON `user_sessions` (`previous_refresh_token_hash`);

CREATE INDEX `idx_user_sessions_username_revoked` ON `user_sessions` (`username`,`revoked`);

CREATE INDEX `idx_users_active` ON `users` (`is_deleted`);

CREATE INDEX `idx_users_assigned_hub` ON `users` (`assigned_hub_code`);

CREATE INDEX `idx_users_assigned_shipper` ON `users` (`assigned_shipper_code`);

CREATE INDEX `idx_users_company_id` ON `users` (`company_id`);

CREATE INDEX `idx_users_customer_id` ON `users` (`customer_id`);

CREATE INDEX `idx_users_email` ON `users` (`email`);

CREATE INDEX `idx_users_username` ON `users` (`username`);

CREATE INDEX `idx_vehicle_active` ON `vehicle` (`is_deleted`);

CREATE INDEX `idx_vehicle_status` ON `vehicle` (`status`);

CREATE INDEX `ix_b2b_contracts_customer_id_page` ON `b2b_contracts` (`customer_id`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_b2b_contracts_deleted_page` ON `b2b_contracts` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_b2b_contracts_page_order` ON `b2b_contracts` (`created_at`,`id`);

CREATE INDEX `ix_b2b_contracts_shipment_code_page` ON `b2b_contracts` (`shipment_code`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_branches_deleted_page` ON `branches` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_branches_page_order` ON `branches` (`created_at`,`id`);

CREATE INDEX `ix_business_email_inbox_page` ON `business_email_inbox` (`created_at`,`id`);

CREATE INDEX `ix_carbon_report_export_page_order` ON `carbon_report_export` (`exported_at`,`id`);

CREATE INDEX `ix_companies_deleted_page` ON `companies` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_companies_page_order` ON `companies` (`created_at`,`id`);

CREATE INDEX `ix_company_applications_review_page` ON `company_applications` (`status`,`submitted_at`,`id`);

CREATE INDEX `ix_container_assigned_driver_id_page` ON `container` (`assigned_driver_id`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_container_code_lookup` ON `container` (`assigned_shipment_code`,`is_deleted`);

CREATE INDEX `ix_container_deleted_page` ON `container` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_container_page_order` ON `container` (`created_at`,`id`);

CREATE INDEX `ix_container_shipment_lookup` ON `container` (`assigned_shipment_id`,`is_deleted`);

CREATE INDEX `ix_contract_mail_inbox_page` ON `contract_mail_inbox` (`created_at`,`id`);

CREATE INDEX `ix_contract_shipment_latest` ON `b2b_contracts` (`customer_id`,`shipment_code`,`created_at`,`id`);

CREATE INDEX `ix_driver_deleted_page` ON `driver` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_driver_page_order` ON `driver` (`created_at`,`id`);

CREATE INDEX `ix_emergency_notification_page_order` ON `emergency_notification` (`created_at`,`id`);

CREATE INDEX `ix_field_incident_deleted_page` ON `field_incident` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_field_incident_page_order` ON `field_incident` (`created_at`,`id`);

CREATE INDEX `ix_job_applications_page` ON `job_applications` (`created_at`,`id`);

CREATE INDEX `ix_payment_email_inbox_page` ON `payment_email_inbox` (`created_at`,`event_id`);

CREATE INDEX `ix_payment_shipment_latest` ON `payment_transactions` (`customer_id`,`shipment_code`,`created_at`,`id`);

CREATE INDEX `ix_payment_transactions_customer_id_page` ON `payment_transactions` (`customer_id`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_payment_transactions_deleted_page` ON `payment_transactions` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_payment_transactions_page_order` ON `payment_transactions` (`created_at`,`id`);

CREATE INDEX `ix_payment_transactions_payment_status_page` ON `payment_transactions` (`payment_status`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_shipment_customer_id_page` ON `shipment` (`customer_id`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_shipment_deleted_page` ON `shipment` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_shipment_page_order` ON `shipment` (`created_at`,`id`);

CREATE INDEX `ix_staff_profiles_branch_id_page` ON `staff_profiles` (`branch_id`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_staff_profiles_deleted_page` ON `staff_profiles` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_staff_profiles_page_order` ON `staff_profiles` (`created_at`,`id`);

CREATE INDEX `ix_staff_profiles_role_code_page` ON `staff_profiles` (`role_code`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_trip_deleted_page` ON `trip` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_trip_driver_id_page` ON `trip` (`driver_id`,`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_trip_page_order` ON `trip` (`created_at`,`id`);

CREATE INDEX `ix_users_active_company_count` ON `users` (`company_id`);

CREATE INDEX `ix_users_deleted_page` ON `users` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_users_page_order` ON `users` (`created_at`,`id`);

CREATE INDEX `ix_vehicle_deleted_page` ON `vehicle` (`is_deleted`,`created_at`,`id`);

CREATE INDEX `ix_vehicle_page_order` ON `vehicle` (`created_at`,`id`);

CREATE INDEX `payment_email_callback_pending` ON `payment_email_inbox` (`created_at`);

CREATE INDEX `payment_email_pending` ON `payment_email_inbox` (`next_attempt_at`);

CREATE INDEX `payment_evidence_pending` ON `payment_evidence` (`next_attempt_at`);

CREATE UNIQUE INDEX `uq_container_inspection_number` ON `container_safety_inspection` (`container_id`,`inspection_number`);

CREATE INDEX `ix_financial_attempt_time` ON `financial_operation_attempt` (`started_at`,`id`);

CREATE INDEX `ix_financial_attempt_trace` ON `financial_operation_attempt` (`trace_id`,`started_at`,`id`);

CREATE INDEX `ix_financial_attempt_reference` ON `financial_operation_attempt` (`reference`,`started_at`,`id`);

CREATE INDEX `ix_financial_transition_time` ON `financial_transition` (`created_at`,`operation`,`from_state`,`to_state`);

CREATE INDEX `ix_financial_transition_attempt` ON `financial_transition` (`attempt_id`);
