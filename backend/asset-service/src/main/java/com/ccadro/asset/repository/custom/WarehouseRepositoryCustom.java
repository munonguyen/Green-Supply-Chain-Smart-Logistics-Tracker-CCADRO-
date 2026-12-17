package com.ccadro.asset.repository.custom;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface WarehouseRepositoryCustom {
    PageResult<Map<String, Object>> findWarehouseRegistry(Map<String, String> parameters, PageInput page);

    PageResult<Map<String, Object>> findWarehouseBalance(Map<String, String> parameters, PageInput page);

    PageResult<Map<String, Object>> findWarehouseRelease(Map<String, String> parameters, PageInput page);

    List<Map<String, Object>> findWarehouseLoadCheck(UUID id);

    int insertWarehouseRegistry(String code, String ownerCustomerId, String authority, String key, String username);

    int insertWarehouseBalance(UUID stockId, String code, String sku, String lot, String unit, LocalDate expiresOn);

    List<Map<String, Object>> lockWarehouseRelease(String code, String reference);

    List<Map<String, Object>> findShipment(UUID shipmentId);

    int insertWarehouseRelease(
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
            String signature);

    int insertWarehouseReleaseLine(
            UUID lineId,
            UUID releaseId,
            Object manifestItemId,
            UUID stockId,
            String sku,
            String lot,
            String unit,
            BigDecimal quantity);

    Integer countWarehouseLoadCheck(String itemId);

    int insertWarehouseLoadCheck(UUID id, String itemId, int parcelCount, BigDecimal weightKg);

    int updateWarehouseReleaseLine(UUID id);

    int updateWarehouseRelease(String username, String evidenceReference, UUID id);

    int updateWarehouseReleaseForCancel(UUID id);

    int updateWarehouseReleaseLineForReturnStock(BigDecimal quantity, UUID lineId);

    Integer countWarehouseReleaseLine(UUID id);

    int updateWarehouseReleaseForReturnStock(Object state, UUID id);

    BigDecimal findShipmentForAssertPrepared(UUID assignedShipmentId);

    BigDecimal findContainerCargoManifestItem(UUID assignedShipmentId);

    List<Map<String, Object>> findWarehouseLoadCheckForAssertPrepared(
            UUID id, String containerCode, UUID assignedShipmentId);

    List<Map<String, Object>> lockWarehouseReleaseForIssueForDeparture(String containerCode, UUID assignedShipmentId);

    int updateWarehouseReleaseForIssueForDeparture(UUID id);

    List<Map<String, Object>> findContainerCargoManifestItemForConfirmReceipt(
            String containerCode, String shipmentCode);

    Integer countWarehouseLoadCheckForConfirmReceipt(Object manifestItemId, Object shipmentId, String containerCode);

    List<Map<String, Object>> findContainerManifestReceipt(String containerCode, String shipmentCode);

    int insertContainerManifestReceipt(
            UUID id,
            String containerCode,
            String shipmentCode,
            String hubCode,
            int parcelCount,
            BigDecimal weightKg,
            String sealNumber,
            String evidenceReference,
            String username,
            String fingerprint);

    int updateContainerCargoManifestItem(String containerCode, String shipmentCode);

    int updateWarehouseReleaseForConfirmReceipt(String containerCode, Object shipmentId);

    Map<String, Object> findContainerManifestReceiptForConfirmReceipt(UUID id);

    List<Map<String, Object>> findWarehouseReleaseLine(Map<String, List<String>> toList);

    Integer countWarehouseReleaseLineForAssertManifestEditable(UUID itemId);

    List<Map<String, Object>> lockWarehouseRegistry(String code, boolean lock);

    List<Map<String, Object>> lockWarehouseReleaseForReleaseForUpdate(UUID id);

    List<Map<String, Object>> findWarehouseReleaseForReleaseRow(UUID id);

    List<Map<String, Object>> findWarehouseReleaseLineForLines(UUID id);

    List<Map<String, Object>> lockContainer(String code);

    Integer countContainerControlStage(String code);

    List<Map<String, Object>> findContainerCargoManifestItemForManifestItem(
            String code, String containerCode, String shipmentCode);

    List<Map<String, Object>> lockWarehouseBalance(String code, String sku, String lot, String unit);

    List<Map<String, Object>> lockWarehouseEvent(String code, String kind, String reference);

    int insertWarehouseEvent(
            UUID id,
            String code,
            String kind,
            String reference,
            String hash,
            UUID result,
            String username,
            String trace,
            String evidence);

    int updateWarehouseBalance(BigDecimal hand, BigDecimal allocated, UUID stock);

    int insertWarehouseMovement(
            UUID randomUUID, UUID event, UUID stock, UUID line, BigDecimal hand, BigDecimal allocated);
}
