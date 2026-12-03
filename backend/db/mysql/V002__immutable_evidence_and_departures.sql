-- Keep evidence immutable independently of service authorization.
DELIMITER $$
CREATE FUNCTION unaccent_immutable(value LONGTEXT CHARACTER SET utf8mb4)
RETURNS LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci
DETERMINISTIC NO SQL
RETURN value$$
CREATE TRIGGER payment_evidence_no_delete BEFORE DELETE ON payment_evidence FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Payment evidence cannot be deleted'; END$$
CREATE TRIGGER payment_evidence_immutable BEFORE UPDATE ON payment_evidence FOR EACH ROW
BEGIN
 IF NOT (NEW.id <=> OLD.id AND NEW.transaction_code <=> OLD.transaction_code
 AND NEW.owner_username <=> OLD.owner_username AND NEW.recipient_email <=> OLD.recipient_email
 AND NEW.snapshot_json <=> OLD.snapshot_json AND NEW.snapshot_sha256 <=> OLD.snapshot_sha256
 AND NEW.html_content <=> OLD.html_content AND NEW.html_sha256 <=> OLD.html_sha256
 AND NEW.created_at <=> OLD.created_at) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Payment evidence content is immutable'; END IF;
END$$
CREATE TRIGGER payment_email_no_delete BEFORE DELETE ON payment_email_inbox FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Payment email evidence cannot be deleted'; END$$
CREATE TRIGGER payment_email_immutable BEFORE UPDATE ON payment_email_inbox FOR EACH ROW
BEGIN
 IF NOT (NEW.event_id <=> OLD.event_id AND NEW.recipient_email <=> OLD.recipient_email
 AND NEW.subject <=> OLD.subject AND NEW.snapshot_json <=> OLD.snapshot_json
 AND NEW.snapshot_sha256 <=> OLD.snapshot_sha256 AND NEW.html_content <=> OLD.html_content
 AND NEW.html_sha256 <=> OLD.html_sha256 AND NEW.created_at <=> OLD.created_at) THEN
 SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Payment email content is immutable'; END IF;
 SET NEW.status_version=OLD.status_version+IF(NEW.status <=> OLD.status,0,1);
END$$
CREATE TRIGGER payment_email_attempt_no_update BEFORE UPDATE ON payment_email_attempt FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Payment email attempts are append-only'; END$$
CREATE TRIGGER payment_email_attempt_no_delete BEFORE DELETE ON payment_email_attempt FOR EACH ROW
BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Payment email attempts are append-only'; END$$
CREATE TRIGGER capture_transport_departure AFTER INSERT ON container_control_stage FOR EACH ROW
BEGIN
 IF NEW.stage='DEPARTURE' THEN
 INSERT INTO container_transport_departure(round_id,container_id,shipment_id,driver_id,vehicle_id,departed_at,cargo)
 SELECT NEW.round_id,c.id,s.id,c.assigned_driver_id,c.assigned_vehicle_id,NEW.completed_at,
 COALESCE((SELECT JSON_ARRAYAGG(JSON_OBJECT('itemCode',m.item_code,'name',m.cargo_name,
 'category',m.cargo_category,'weightKg',m.weight_kg,'parcelCount',m.parcel_count))
 FROM container_cargo_manifest_item m WHERE m.container_code=c.container_code
 AND m.shipment_code=s.shipment_code AND NOT m.is_deleted),JSON_ARRAY())
 FROM container_control_round r JOIN container c ON c.container_code=r.container_code
 JOIN shipment s ON s.id=c.assigned_shipment_id WHERE r.id=NEW.round_id;
 END IF;
END$$
DELIMITER ;
