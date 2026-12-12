-- Fields accepted by booking APIs must round-trip through SQL instead of disappearing.
ALTER TABLE shipment
  ADD COLUMN cargo_type VARCHAR(200) NULL,
  ADD COLUMN is_hazardous BOOLEAN NULL,
  ADD COLUMN pickup_time_planned DATETIME(6) NULL,
  ADD COLUMN delivery_deadline DATETIME(6) NULL,
  ADD COLUMN booking_notes TEXT NULL,
  ADD COLUMN requested_powertrain VARCHAR(30) NULL;
-- container_type_required already exists in V001; it is a request, not an assignment.
