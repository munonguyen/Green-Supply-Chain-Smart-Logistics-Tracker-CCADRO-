-- Bind new GPS packets to the effective route at the time of ingestion.
ALTER TABLE container_device_packet ADD COLUMN route_version_id UUID REFERENCES route_version(id);
