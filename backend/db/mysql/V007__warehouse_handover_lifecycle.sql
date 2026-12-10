-- A container is reusable after physical handover; issued source stock remains an audit record.
ALTER TABLE warehouse_release ADD COLUMN handed_over_at DATETIME(6) NULL;
DROP TRIGGER warehouse_container_assignment_guard;
DELIMITER $$
CREATE TRIGGER warehouse_container_assignment_guard BEFORE UPDATE ON container FOR EACH ROW
BEGIN
 IF ((NEW.is_deleted AND NOT OLD.is_deleted) OR NOT (NEW.assigned_shipment_id <=> OLD.assigned_shipment_id)
     OR NOT (NEW.assigned_shipment_code <=> OLD.assigned_shipment_code)) AND EXISTS(
  SELECT 1 FROM warehouse_release WHERE container_code=OLD.container_code AND handed_over_at IS NULL
   AND state IN('ALLOCATED','LOADED','ISSUED','PARTIAL_RETURN'))
 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Resolve active warehouse releases before replacing container assignment'; END IF;
END$$
DELIMITER ;
