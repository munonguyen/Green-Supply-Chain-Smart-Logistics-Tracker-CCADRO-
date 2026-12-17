package com.ccadro.asset.repository.custom;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.pagination.JdbcPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class WarehouseRepositoryCustomImpl implements WarehouseRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public PageResult<Map<String, Object>> findWarehouseRegistry(Map<String, String> parameters, PageInput page) {
        return JdbcPages.query(
                jdbc,
                "SELECT code,owner_customer_id,authority,external_key_alias,created_at FROM"
                        + " warehouse_registry WHERE (:owner='' OR owner_customer_id=:owner)",
                "code",
                parameters,
                page);
    }

    @Override
    public PageResult<Map<String, Object>> findWarehouseBalance(Map<String, String> parameters, PageInput page) {
        return JdbcPages.query(
                jdbc,
                "SELECT b.*,b.on_hand-b.allocated AS available FROM warehouse_balance b WHERE"
                        + " warehouse_code=:code",
                "sku_code,lot_code,unit_code,id",
                parameters,
                page);
    }

    @Override
    public PageResult<Map<String, Object>> findWarehouseRelease(Map<String, String> parameters, PageInput page) {
        return JdbcPages.query(
                jdbc,
                "SELECT r.*,w.authority FROM warehouse_release r JOIN warehouse_registry w ON"
                        + " w.code=r.warehouse_code WHERE (:owner='' OR w.owner_customer_id=:owner)",
                "created_at DESC,id DESC",
                parameters,
                page);
    }

    @Override
    public List<Map<String, Object>> findWarehouseLoadCheck(UUID id) {
        return jdbc.queryForList(
                "SELECT c.*,i.item_code FROM warehouse_load_check c JOIN container_cargo_manifest_item"
                        + " i ON i.id=c.manifest_item_id WHERE release_id=?",
                id);
    }

    @Override
    public int insertWarehouseRegistry(
            String code, String ownerCustomerId, String authority, String key, String username) {
        return jdbc.update(
                "INSERT INTO"
                        + " warehouse_registry(code,owner_customer_id,authority,external_key_alias,created_by)"
                        + " VALUES(?,?,?,?,?)",
                code,
                ownerCustomerId,
                authority,
                key,
                username);
    }

    @Override
    public int insertWarehouseBalance(
            UUID stockId, String code, String sku, String lot, String unit, LocalDate expiresOn) {
        return jdbc.update(
                "INSERT INTO warehouse_balance(id,warehouse_code,sku_code,lot_code,unit_code,expires_on)"
                        + " VALUES(?,?,?,?,?,?)",
                stockId,
                code,
                sku,
                lot,
                unit,
                expiresOn);
    }

    @Override
    public List<Map<String, Object>> lockWarehouseRelease(String code, String reference) {
        return jdbc.queryForList(
                "SELECT id,source_payload_hash FROM warehouse_release WHERE warehouse_code=? AND"
                        + " reference_code=? FOR UPDATE",
                code,
                reference);
    }

    @Override
    public List<Map<String, Object>> findShipment(UUID shipmentId) {
        return jdbc.queryForList(
                "SELECT customer_id,shipment_code FROM shipment WHERE id=? AND NOT is_deleted FOR" + " UPDATE",
                shipmentId);
    }

    @Override
    public int insertWarehouseRelease(
            UUID releaseId,
            String code,
            String referenceCode,
            UUID shipmentId,
            String containerCode,
            Object sourceRevision,
            Object sourceIssuedAt,
            String payloadHash,
            boolean signatureVerified,
            Object expiresAt,
            String username,
            String signedDocument,
            String signature) {
        return jdbc.update(
                "INSERT INTO"
                        + " warehouse_release(id,warehouse_code,reference_code,shipment_id,container_code,state,source_revision,source_issued_at,source_payload_hash,signature_verified,expires_at,created_by,source_document,source_signature)"
                        + " VALUES(?,?,?,?,?,'ALLOCATED',?,?,?,?,?,?,?,?)",
                releaseId,
                code,
                referenceCode,
                shipmentId,
                containerCode,
                sourceRevision,
                sourceIssuedAt,
                payloadHash,
                signatureVerified,
                expiresAt,
                username,
                signedDocument,
                signature);
    }

    @Override
    public int insertWarehouseReleaseLine(
            UUID lineId,
            UUID releaseId,
            Object manifestItemId,
            UUID stockId,
            String sku,
            String lot,
            String unit,
            BigDecimal quantity) {
        return jdbc.update(
                "INSERT INTO"
                        + " warehouse_release_line(id,release_id,manifest_item_id,stock_id,sku_code,lot_code,unit_code,quantity)"
                        + " VALUES(?,?,?,?,?,?,?,?)",
                lineId,
                releaseId,
                manifestItemId,
                stockId,
                sku,
                lot,
                unit,
                quantity);
    }

    @Override
    public Integer countWarehouseLoadCheck(String itemId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM warehouse_load_check c JOIN warehouse_release r ON"
                        + " r.id=c.release_id WHERE c.manifest_item_id=? AND r.state"
                        + " IN('LOADED','ISSUED','PARTIAL_RETURN')",
                Integer.class,
                itemId);
    }

    @Override
    public int insertWarehouseLoadCheck(UUID id, String itemId, int parcelCount, BigDecimal weightKg) {
        return jdbc.update(
                "INSERT INTO warehouse_load_check(release_id,manifest_item_id,parcel_count,weight_kg)"
                        + " VALUES(?,?,?,?)",
                id,
                itemId,
                parcelCount,
                weightKg);
    }

    @Override
    public int updateWarehouseReleaseLine(UUID id) {
        return jdbc.update("UPDATE warehouse_release_line SET loaded_quantity=quantity WHERE release_id=?", id);
    }

    @Override
    public int updateWarehouseRelease(String username, String evidenceReference, UUID id) {
        return jdbc.update(
                "UPDATE warehouse_release SET state='LOADED',loaded_by=?,load_reference=?,loaded_at=NOW(6)"
                        + " WHERE id=?",
                username,
                evidenceReference,
                id);
    }

    @Override
    public int updateWarehouseReleaseForCancel(UUID id) {
        return jdbc.update("UPDATE warehouse_release SET state='CANCELLED' WHERE id=?", id);
    }

    @Override
    public int updateWarehouseReleaseLineForReturnStock(BigDecimal quantity, UUID lineId) {
        return jdbc.update(
                "UPDATE warehouse_release_line SET returned_quantity=returned_quantity+? WHERE id=?", quantity, lineId);
    }

    @Override
    public Integer countWarehouseReleaseLine(UUID id) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM warehouse_release_line WHERE release_id=? AND" + " returned_quantity<quantity",
                Integer.class,
                id);
    }

    @Override
    public int updateWarehouseReleaseForReturnStock(Object state, UUID id) {
        return jdbc.update("UPDATE warehouse_release SET state=? WHERE id=?", state, id);
    }

    @Override
    public BigDecimal findShipmentForAssertPrepared(UUID assignedShipmentId) {
        return jdbc.queryForObject(
                "SELECT cargo_weight_tons*1000 FROM shipment WHERE id=? AND NOT is_deleted",
                BigDecimal.class,
                assignedShipmentId);
    }

    @Override
    public BigDecimal findContainerCargoManifestItem(UUID assignedShipmentId) {
        return jdbc.queryForObject(
                "SELECT COALESCE(SUM(i.weight_kg),0) FROM container_cargo_manifest_item i JOIN"
                        + " container c ON c.container_code=i.container_code AND"
                        + " c.assigned_shipment_code=i.shipment_code WHERE c.assigned_shipment_id=? AND NOT"
                        + " c.is_deleted AND NOT i.is_deleted",
                BigDecimal.class,
                assignedShipmentId);
    }

    @Override
    public List<Map<String, Object>> findWarehouseLoadCheckForAssertPrepared(
            UUID id, String containerCode, UUID assignedShipmentId) {
        return jdbc.queryForList(
                "SELECT c.*,r.id AS"
                        + " release_id,r.state,r.expires_at,r.signature_verified,w.authority,r.source_payload_hash"
                        + " FROM warehouse_load_check c JOIN warehouse_release r ON r.id=c.release_id"
                        + " JOIN warehouse_registry w ON w.code=r.warehouse_code WHERE"
                        + " c.manifest_item_id=? AND r.container_code=? AND r.shipment_id=? AND r.state"
                        + " IN('LOADED','ISSUED') ORDER BY r.id",
                id,
                containerCode,
                assignedShipmentId);
    }

    @Override
    public List<Map<String, Object>> lockWarehouseReleaseForIssueForDeparture(
            String containerCode, UUID assignedShipmentId) {
        return jdbc.queryForList(
                "SELECT * FROM warehouse_release WHERE container_code=? AND shipment_id=? AND"
                        + " state='LOADED' ORDER BY warehouse_code,id FOR UPDATE",
                containerCode,
                assignedShipmentId);
    }

    @Override
    public int updateWarehouseReleaseForIssueForDeparture(UUID id) {
        return jdbc.update(
                "UPDATE warehouse_release SET state='ISSUED',issued_at=NOW(6) WHERE id=? AND" + " state='LOADED'", id);
    }

    @Override
    public List<Map<String, Object>> findContainerCargoManifestItemForConfirmReceipt(
            String containerCode, String shipmentCode) {
        return jdbc.queryForList(
                "SELECT * FROM container_cargo_manifest_item WHERE container_code=? AND shipment_code=?"
                        + " AND NOT is_deleted ORDER BY item_code",
                containerCode,
                shipmentCode);
    }

    @Override
    public Integer countWarehouseLoadCheckForConfirmReceipt(
            Object manifestItemId, Object shipmentId, String containerCode) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM warehouse_load_check c JOIN warehouse_release r ON"
                        + " r.id=c.release_id WHERE c.manifest_item_id=? AND r.shipment_id=? AND"
                        + " r.container_code=? AND r.state='ISSUED'",
                Integer.class,
                manifestItemId,
                shipmentId,
                containerCode);
    }

    @Override
    public List<Map<String, Object>> findContainerManifestReceipt(String containerCode, String shipmentCode) {
        return jdbc.queryForList(
                "SELECT * FROM container_manifest_receipt WHERE container_code=? AND shipment_code=?",
                containerCode,
                shipmentCode);
    }

    @Override
    public int insertContainerManifestReceipt(
            UUID id,
            String containerCode,
            String shipmentCode,
            String hubCode,
            int parcelCount,
            BigDecimal weightKg,
            String sealNumber,
            String evidenceReference,
            String username,
            String fingerprint) {
        return jdbc.update(
                "INSERT INTO"
                        + " container_manifest_receipt(id,container_code,shipment_code,hub_code,parcel_count,weight_kg,seal_number,evidence_reference,received_by,manifest_hash)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?)",
                id,
                containerCode,
                shipmentCode,
                hubCode,
                parcelCount,
                weightKg,
                sealNumber,
                evidenceReference,
                username,
                fingerprint);
    }

    @Override
    public int updateContainerCargoManifestItem(String containerCode, String shipmentCode) {
        return jdbc.update(
                "UPDATE container_cargo_manifest_item SET dispatch_status='AT_HUB',updated_at=NOW(6) WHERE"
                        + " container_code=? AND shipment_code=? AND NOT is_deleted",
                containerCode,
                shipmentCode);
    }

    @Override
    public int updateWarehouseReleaseForConfirmReceipt(String containerCode, Object shipmentId) {
        return jdbc.update(
                "UPDATE warehouse_release SET handed_over_at=NOW(6) WHERE container_code=? AND"
                        + " shipment_id=? AND state='ISSUED' AND handed_over_at IS NULL",
                containerCode,
                shipmentId);
    }

    @Override
    public Map<String, Object> findContainerManifestReceiptForConfirmReceipt(UUID id) {
        return jdbc.queryForMap("SELECT * FROM container_manifest_receipt WHERE id=?", id);
    }

    @Override
    public List<Map<String, Object>> findWarehouseReleaseLine(Map<String, List<String>> toList) {
        return new NamedParameterJdbcTemplate(jdbc)
                .queryForList(
                        "SELECT l.manifest_item_id,l.sku_code AS skuCode,l.lot_code AS"
                                + " lotNumber,l.unit_code AS unit,l.quantity,r.warehouse_code AS"
                                + " warehouseCode,r.reference_code AS sourceReference,r.state AS"
                                + " releaseState,w.authority FROM warehouse_release_line l JOIN"
                                + " warehouse_release r ON r.id=l.release_id JOIN warehouse_registry w ON"
                                + " w.code=r.warehouse_code WHERE l.manifest_item_id IN (:ids) AND r.state NOT"
                                + " IN('CANCELLED','RETURNED') ORDER BY l.sku_code,l.lot_code,l.id",
                        toList);
    }

    @Override
    public Integer countWarehouseReleaseLineForAssertManifestEditable(UUID itemId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM warehouse_release_line l JOIN warehouse_release r ON"
                        + " r.id=l.release_id WHERE l.manifest_item_id=? AND r.state"
                        + " IN('ALLOCATED','LOADED','ISSUED','PARTIAL_RETURN')",
                Integer.class,
                itemId);
    }

    @Override
    public List<Map<String, Object>> lockWarehouseRegistry(String code, boolean lock) {
        return jdbc.queryForList("SELECT * FROM warehouse_registry WHERE code=?" + (lock ? " FOR UPDATE" : ""), code);
    }

    @Override
    public List<Map<String, Object>> lockWarehouseReleaseForReleaseForUpdate(UUID id) {
        return jdbc.queryForList("SELECT * FROM warehouse_release WHERE id=? FOR UPDATE", id);
    }

    @Override
    public List<Map<String, Object>> findWarehouseReleaseForReleaseRow(UUID id) {
        return jdbc.queryForList("SELECT * FROM warehouse_release WHERE id=?", id);
    }

    @Override
    public List<Map<String, Object>> findWarehouseReleaseLineForLines(UUID id) {
        return jdbc.queryForList(
                "SELECT l.*,i.item_code FROM warehouse_release_line l JOIN container_cargo_manifest_item i"
                        + " ON i.id=l.manifest_item_id WHERE release_id=? ORDER BY l.id",
                id);
    }

    @Override
    public List<Map<String, Object>> lockContainer(String code) {
        return jdbc.queryForList("SELECT * FROM container WHERE container_code=? AND NOT is_deleted FOR UPDATE", code);
    }

    @Override
    public Integer countContainerControlStage(String code) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM container_control_stage s JOIN container_control_round r ON"
                        + " r.id=s.round_id WHERE r.container_code=? AND s.stage='PREPARATION' AND"
                        + " r.round_number=(SELECT MAX(x.round_number) FROM container_control_round x WHERE"
                        + " x.container_code=?)",
                Integer.class,
                code,
                code);
    }

    @Override
    public List<Map<String, Object>> findContainerCargoManifestItemForManifestItem(
            String code, String containerCode, String shipmentCode) {
        return jdbc.queryForList(
                "SELECT * FROM container_cargo_manifest_item WHERE item_code=? AND container_code=? AND"
                        + " shipment_code=? AND NOT is_deleted",
                code,
                containerCode,
                shipmentCode);
    }

    @Override
    public List<Map<String, Object>> lockWarehouseBalance(String code, String sku, String lot, String unit) {
        return jdbc.queryForList(
                "SELECT * FROM warehouse_balance WHERE warehouse_code=? AND sku_code=? AND lot_code=?"
                        + " AND unit_code=? FOR UPDATE",
                code,
                sku,
                lot,
                unit);
    }

    @Override
    public List<Map<String, Object>> lockWarehouseEvent(String code, String kind, String reference) {
        return jdbc.queryForList(
                "SELECT * FROM warehouse_event WHERE warehouse_code=? AND kind=? AND reference_code=?" + " FOR UPDATE",
                code,
                kind,
                reference);
    }

    @Override
    public int insertWarehouseEvent(
            UUID id,
            String code,
            String kind,
            String reference,
            String hash,
            UUID result,
            String username,
            String trace,
            String evidence) {
        return jdbc.update(
                "INSERT INTO"
                        + " warehouse_event(id,warehouse_code,kind,reference_code,request_hash,result_id,actor,trace_id,evidence_reference)"
                        + " VALUES(?,?,?,?,?,?,?,?,?)",
                id,
                code,
                kind,
                reference,
                hash,
                result,
                username,
                trace,
                evidence);
    }

    @Override
    public int updateWarehouseBalance(BigDecimal hand, BigDecimal allocated, UUID stock) {
        return jdbc.update(
                "UPDATE warehouse_balance SET on_hand=on_hand+?,allocated=allocated+? WHERE id=? AND"
                        + " on_hand+?>=0 AND allocated+?>=0 AND allocated+?<=on_hand+?",
                hand,
                allocated,
                stock,
                hand,
                allocated,
                allocated,
                hand);
    }

    @Override
    public int insertWarehouseMovement(
            UUID randomUUID, UUID event, UUID stock, UUID line, BigDecimal hand, BigDecimal allocated) {
        return jdbc.update(
                "INSERT INTO"
                        + " warehouse_movement(id,event_id,stock_id,release_line_id,on_hand_delta,allocated_delta)"
                        + " VALUES(?,?,?,?,?,?)",
                randomUUID,
                event,
                stock,
                line,
                hand,
                allocated);
    }
}
