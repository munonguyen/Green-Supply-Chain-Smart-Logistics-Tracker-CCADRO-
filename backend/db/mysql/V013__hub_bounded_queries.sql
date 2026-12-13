-- Display search stays in MySQL. Leading-wildcard LIKE is still a scoped scan, not FULLTEXT.
ALTER TABLE container_cargo_manifest_item
 ADD COLUMN search_document LONGTEXT COLLATE utf8mb4_0900_ai_ci GENERATED ALWAYS AS
 (LOWER(REPLACE(CONCAT_WS(' ',item_code,cargo_name,consignee_name,delivery_address,
 delivery_zone_name,assigned_shipper_code,assigned_shipper_name,sender_name,container_code),'đ','d'))) STORED;
CREATE INDEX hub_manifest_page ON container_cargo_manifest_item(hub_code,is_deleted,item_code,id);
CREATE INDEX hub_manifest_shipper_page ON container_cargo_manifest_item(hub_code,assigned_shipper_code,is_deleted,item_code,id);
CREATE INDEX hub_shippers_page ON hub_local_shipper(hub_code,shipper_code,id);
CREATE INDEX hub_ranges_page ON hub_task_range_assignment(hub_code,assigned_at,id);
CREATE INDEX hub_ranges_shipper_page ON hub_task_range_assignment(hub_code,shipper_code,assigned_at,id);
CREATE INDEX hub_settlements_page ON hub_shipper_shift_settlement(hub_code,settled_at,id);
CREATE INDEX hub_settlements_shipper_page ON hub_shipper_shift_settlement(hub_code,shipper_code,settled_at,id);
CREATE INDEX hub_receipts_page ON hub_shipper_cod_remittance(hub_code,remitted_at,id);
CREATE INDEX hub_receipts_shipper_page ON hub_shipper_cod_remittance(hub_code,shipper_code,remitted_at,id);
CREATE INDEX hub_inbound_page ON third_party_shipper_handover(hub_code,updated_at,id);
