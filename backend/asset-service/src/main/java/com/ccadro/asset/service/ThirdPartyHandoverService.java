package com.ccadro.asset.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.asset.dto.request.ContainerManifestItemCreateRequest;
import com.ccadro.asset.dto.request.ManifestItemStatusUpdateRequest;
import com.ccadro.asset.dto.request.ThirdPartyHandoverUpdateRequest;
import com.ccadro.asset.dto.response.ContainerCargoManifestItemResponse;
import com.ccadro.asset.dto.response.HubLocalShipperResponse;
import com.ccadro.asset.dto.response.LocalDistributionHubResponse;
import com.ccadro.asset.dto.response.ThirdPartyHandoverResponse;
import com.ccadro.asset.entity.ContainerCargoManifestItem;
import com.ccadro.asset.entity.HubLocalShipper;
import com.ccadro.asset.entity.LocalDistributionHub;
import com.ccadro.asset.entity.ThirdPartyHandover;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.mapper.HandoverMapper;
import com.ccadro.asset.repository.ContainerCargoManifestItemRepository;
import com.ccadro.asset.repository.HubLocalShipperRepository;
import com.ccadro.asset.repository.LocalDistributionHubRepository;
import com.ccadro.asset.repository.ThirdPartyHandoverRepository;
import com.ccadro.asset.validation.AssetBusinessValidator;
import com.ccadro.asset.warehouse.WarehouseService;
import com.ccadro.pagination.utils.TextSearchUtils;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@Transactional(readOnly = true)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@RequiredArgsConstructor
public class ThirdPartyHandoverService {
    private final HandoverMapper handoverMapper;

    private static final double EARTH_RADIUS_KM = 6371.0;

    ThirdPartyHandoverRepository handoverRepository;
    LocalDistributionHubRepository hubRepository;
    HubLocalShipperRepository hubShipperRepository;
    ContainerCargoManifestItemRepository manifestItemRepository;
    AssetBusinessValidator assetBusinessValidator;
    ContainerManifestPolicy manifestPolicy;
    WarehouseService warehouse;

    public List<ThirdPartyHandoverResponse> getAllHandovers() {
        return handoverRepository.findAllByOrderByUpdatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    public List<LocalDistributionHubResponse> getAllHubs() {
        return hubRepository.findAllByOrderByHubCodeAsc().stream()
                .map(this::toHubResponse)
                .toList();
    }

    public List<HubLocalShipperResponse> getShippersByHub(String hubCode) {
        List<HubLocalShipper> shippers = (hubCode == null || hubCode.isBlank())
                ? hubShipperRepository.findAllByOrderByHubCodeAscShipperCodeAsc()
                : hubShipperRepository.findByHubCodeOrderByShipperCodeAsc(hubCode.trim());
        return shippers.stream().map(this::toShipperResponse).toList();
    }

    public List<ContainerCargoManifestItemResponse> getManifestItems(String hubCode, String containerCode) {
        return getManifestItems(hubCode, containerCode, null, false);
    }

    public List<ContainerCargoManifestItemResponse> getManifestItems(
            String hubCode, String containerCode, String q, boolean includeDeleted) {
        List<ContainerCargoManifestItem> items;
        if (containerCode != null && !containerCode.isBlank()) {
            items = manifestItemRepository.findByContainerCodeOrderByItemCodeAsc(containerCode.trim());
        } else if (hubCode != null && !hubCode.isBlank()) {
            items = manifestItemRepository.findByHubCodeOrderByItemCodeAsc(hubCode.trim());
        } else {
            items = manifestItemRepository.findAllByOrderByItemCodeAsc();
        }
        List<ContainerCargoManifestItem> active = items.stream()
                .filter(m -> includeDeleted || !Boolean.TRUE.equals(m.getIsDeleted()))
                .toList();
        List<ContainerCargoManifestItem> ranked = TextSearchUtils.filterAndRank(
                active,
                q,
                m -> List.of(
                        new TextSearchUtils.WeightedField(m.getItemCode(), 5.0),
                        new TextSearchUtils.WeightedField(m.getCargoName(), 4.5),
                        new TextSearchUtils.WeightedField(m.getConsigneeName(), 4.0),
                        new TextSearchUtils.WeightedField(m.getDeliveryAddress(), 3.0),
                        new TextSearchUtils.WeightedField(m.getDeliveryZoneName(), 3.0),
                        new TextSearchUtils.WeightedField(m.getAssignedShipperCode(), 3.5),
                        new TextSearchUtils.WeightedField(m.getAssignedShipperName(), 3.5),
                        new TextSearchUtils.WeightedField(m.getContainerCode(), 3.0),
                        new TextSearchUtils.WeightedField(m.getShipmentCode(), 3.5)));
        var products = warehouse.productsFor(ranked.stream()
                .map(ContainerCargoManifestItem::getId)
                .filter(Objects::nonNull)
                .toList());
        return ranked.stream()
                .map(item -> {
                    var response = toManifestItemResponse(item);
                    response.setProducts(products.getOrDefault(Objects.toString(item.getId(), ""), List.of()));
                    return response;
                })
                .toList();
    }

    @Transactional
    public ContainerCargoManifestItemResponse createManifestItem(
            String containerCode, ContainerManifestItemCreateRequest request) {
        if (manifestItemRepository.findByItemCode(request.getItemCode().trim()).isPresent()) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT, "Mã sản phẩm đã tồn tại: " + request.getItemCode());
        }
        ContainerCargoManifestItem item = ContainerCargoManifestItem.builder()
                .itemCode(request.getItemCode().trim())
                .containerCode(containerCode.trim())
                .shipmentCode(request.getShipmentCode().trim())
                .hubCode(request.getHubCode().trim())
                .cargoName(request.getCargoName().trim())
                .cargoCategory(request.getCargoCategory().trim())
                .consigneeName(request.getConsigneeName().trim())
                .consigneePhone(request.getConsigneePhone().trim())
                .deliveryAddress(request.getDeliveryAddress().trim())
                .deliveryZoneName(request.getDeliveryZoneName().trim())
                .deliveryLat(request.getDeliveryLat())
                .deliveryLng(request.getDeliveryLng())
                .weightKg(request.getWeightKg())
                .parcelCount(request.getParcelCount())
                .requiredTempC(request.getRequiredTempC())
                .requiresColdChain(request.getRequiresColdChain())
                .slaWindow(request.getSlaWindow().trim())
                .build();
        return toManifestItemResponse(manifestItemRepository.save(item));
    }

    @Transactional
    public ContainerCargoManifestItemResponse softDeleteManifestItem(String itemCode, String deletedBy) {
        ContainerCargoManifestItem item = manifestPolicy.editable(itemCode);
        item.setIsDeleted(true);
        item.setDeletedAt(Instant.now());
        item.setDeletedBy(deletedBy != null && !deletedBy.isBlank() ? deletedBy : "HUB_MANAGER");
        item.setUpdatedAt(Instant.now());
        return toManifestItemResponse(manifestItemRepository.save(item));
    }

    @Transactional
    public ContainerCargoManifestItemResponse restoreManifestItem(String itemCode) {
        ContainerCargoManifestItem item = manifestPolicy.editable(itemCode);
        item.setIsDeleted(false);
        item.setDeletedAt(null);
        item.setDeletedBy(null);
        item.setUpdatedAt(Instant.now());
        return toManifestItemResponse(manifestItemRepository.save(item));
    }

    /**
     * Bước 1: Khi Container tới Trụ sở (hoặc gửi báo trước EDI/ASN), truyền toàn bộ dữ liệu các món
     * hàng hóa trong Container sang hệ thống của Trụ sở đó.
     */
    @Transactional
    public List<ContainerCargoManifestItemResponse> ingestContainerManifestToHub(String containerCode) {
        Instant now = Instant.now();
        var container = manifestPolicy.lock(containerCode.trim());
        List<ContainerCargoManifestItem> items = manifestPolicy.current(container);
        if (items.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Manifest hiện hành rỗng");

        for (ContainerCargoManifestItem item : items) {
            if ("IN_CONTAINER".equalsIgnoreCase(item.getDispatchStatus())) {
                item.setDispatchStatus("SYNCED_TO_HUB");
                item.setUpdatedAt(now);
            }
        }
        manifestItemRepository.saveAll(items);

        handoverRepository.findByContainerCode(containerCode.trim()).ifPresent(handover -> {
            handover.setManifestIngested(true);
            handover.setManifestIngestedAt(now);
            if (!Objects.equals(handover.getShipmentCode(), container.getAssignedShipmentCode()))
                throw new AppException(ErrorCode.CONTAINER_CONTROL_CONFLICT, "Bàn giao không khớp vận đơn hiện hành");
            String payload = String.format(
                    Locale.US,
                    "{\"event\":\"CONTAINER_MANIFEST_INGESTED_TO_HUB\",\"containerCode\":\"%s\",\"hubCode\":\"%s\",\"itemCount\":%d,\"syncedAt\":\"%s\"}",
                    handover.getContainerCode(),
                    handover.getHubCode() != null ? handover.getHubCode() : "HUB_LOCAL",
                    items.size(),
                    now);
            handover.setLastSyncStatus("MANIFEST_INGESTED");
            handover.setLastSyncPayload(payload);
            handover.setLastSyncedAt(now);
            handover.setUpdatedAt(now);
            handoverRepository.save(handover);
        });

        return items.stream().map(this::toManifestItemResponse).toList();
    }

    /**
     * Bước 2: Hệ thống của Trụ sở tự động phân công từng món đồ cho các Shipper thuộc Trụ sở đó dựa
     * trên khoảng cách địa lý Haversine từ điểm giao của món đồ tới Vị trí được phân công của
     * Shipper, kết hợp kiểm tra điều kiện chuỗi lạnh (Cold-Chain) và tải trọng phương tiện.
     */
    @Transactional
    public List<ContainerCargoManifestItemResponse> autoDispatchManifestByProximity(
            String hubCode, String containerCode) {
        Instant now = Instant.now();
        List<ContainerCargoManifestItem> items;
        if (containerCode != null && !containerCode.isBlank()) {
            items = manifestItemRepository.findByContainerCodeOrderByItemCodeAsc(containerCode.trim());
        } else if (hubCode != null && !hubCode.isBlank()) {
            items = manifestItemRepository.findByHubCodeOrderByItemCodeAsc(hubCode.trim());
        } else {
            items = manifestItemRepository.findAllByOrderByItemCodeAsc();
        }

        for (ContainerCargoManifestItem item : items) {
            if (Boolean.TRUE.equals(item.getIsDeleted()) || !"AT_HUB".equalsIgnoreCase(item.getDispatchStatus())) {
                continue;
            }

            List<HubLocalShipper> hubShippers =
                    hubShipperRepository.findByHubCodeOrderByShipperCodeAsc(item.getHubCode());
            if (hubShippers.isEmpty()) {
                continue;
            }

            HubLocalShipper bestShipper = selectOptimalShipperForCargo(item, hubShippers);
            double distanceKm = calculateHaversineKm(
                    item.getDeliveryLat(),
                    item.getDeliveryLng(),
                    bestShipper.getAssignedLat(),
                    bestShipper.getAssignedLng());
            double roundedDistKm = Math.round(distanceKm * 100.0) / 100.0;
            double score = calculateProximityMatchScore(distanceKm, bestShipper, item);

            item.setDispatchStatus("ASSIGNED_TO_SHIPPER");
            item.setAssignedShipperCode(bestShipper.getShipperCode());
            item.setAssignedShipperName(bestShipper.getFullName());
            item.setProximityDistanceKm(roundedDistKm);
            item.setMatchScore(score);
            item.setDispatchReason(String.format(
                    Locale.US,
                    "Gần vị trí phân công nhất (%.2f km) • %s • %s",
                    roundedDistKm,
                    bestShipper.getAssignedZoneName(),
                    Boolean.TRUE.equals(item.getRequiresColdChain())
                            ? "Đạt chuẩn Xe bảo ôn lạnh"
                            : "Khớp tải trọng tuyến nội khu"));
            item.setAssignedAt(now);
            item.setUpdatedAt(now);

            double nextLoad = (bestShipper.getCurrentLoadKg() != null ? bestShipper.getCurrentLoadKg() : 0.0)
                    + (item.getWeightKg() != null ? item.getWeightKg() : 0.0);
            bestShipper.setCurrentLoadKg(Math.min(bestShipper.getMaxCapacityKg(), nextLoad));
            bestShipper.setActiveItemCount(
                    (bestShipper.getActiveItemCount() != null ? bestShipper.getActiveItemCount() : 0) + 1);
            bestShipper.setUpdatedAt(now);
            hubShipperRepository.save(bestShipper);
        }

        manifestItemRepository.saveAll(items);

        if (containerCode != null && !containerCode.isBlank()) {
            handoverRepository.findByContainerCode(containerCode.trim()).ifPresent(handover -> {
                handover.setManifestIngested(true);
                if (handover.getManifestIngestedAt() == null) {
                    handover.setManifestIngestedAt(now);
                }
                handover.setLastSyncStatus("AUTO_DISPATCHED_BY_PROXIMITY");
                handover.setLastSyncedAt(now);
                handover.setUpdatedAt(now);
                handoverRepository.save(handover);
            });
        }

        return items.stream().map(this::toManifestItemResponse).toList();
    }

    @Transactional
    public ContainerCargoManifestItemResponse assignManifestItemToShipper(String itemCode, String shipperCode) {
        Instant now = Instant.now();
        ContainerCargoManifestItem item = manifestItemRepository
                .findByItemCode(itemCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));
        if (Boolean.TRUE.equals(item.getIsDeleted()) || !"AT_HUB".equals(item.getDispatchStatus()))
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Chỉ phân công hàng đã được kho nhận thực tế");
        HubLocalShipper shipper = hubShipperRepository
                .findByShipperCode(shipperCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.DRIVER_NOT_FOUND));

        double distanceKm = calculateHaversineKm(
                item.getDeliveryLat(), item.getDeliveryLng(), shipper.getAssignedLat(), shipper.getAssignedLng());
        double roundedDistKm = Math.round(distanceKm * 100.0) / 100.0;
        double score = calculateProximityMatchScore(distanceKm, shipper, item);

        item.setDispatchStatus("ASSIGNED_TO_SHIPPER");
        item.setAssignedShipperCode(shipper.getShipperCode());
        item.setAssignedShipperName(shipper.getFullName());
        item.setProximityDistanceKm(roundedDistKm);
        item.setMatchScore(score);
        item.setDispatchReason(String.format(
                Locale.US, "Phân công theo tuyến (%.2f km tới chốt %s)", roundedDistKm, shipper.getAssignedZoneName()));
        item.setAssignedAt(now);
        item.setUpdatedAt(now);

        return toManifestItemResponse(manifestItemRepository.save(item));
    }

    @Transactional
    public ContainerCargoManifestItemResponse updateManifestItemStatus(
            String itemCode, ManifestItemStatusUpdateRequest request) {
        Instant now = Instant.now();
        ContainerCargoManifestItem item = manifestItemRepository
                .findByItemCode(itemCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));

        String nextStatus = request.getDispatchStatus().trim().toUpperCase(Locale.ROOT);
        boolean valid =
                ("ASSIGNED_TO_SHIPPER".equals(item.getDispatchStatus()) && "OUT_FOR_DELIVERY".equals(nextStatus))
                        || ("OUT_FOR_DELIVERY".equals(item.getDispatchStatus())
                                && Set.of("DELIVERED_POD", "DELIVERY_FAILED").contains(nextStatus));
        if (Boolean.TRUE.equals(item.getIsDeleted()) || !valid)
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Chuyển trạng thái hàng không hợp lệ");
        if ("DELIVERED_POD".equals(nextStatus)) {
            if (request.getRecipientPodName() == null
                    || request.getRecipientPodName().isBlank())
                throw new AppException(
                        ErrorCode.INVALID_REQUEST_ARGUMENT, "Cần người nhận thực tế; không tự sinh ePOD");
            item.setRecipientPodName(request.getRecipientPodName().trim());
            item.setDeliveredAt(now);
        }
        item.setDispatchStatus(nextStatus);
        item.setUpdatedAt(now);
        ContainerCargoManifestItem saved = manifestItemRepository.save(item);

        // Item completion never creates or replaces a container-level signed handover.
        return toManifestItemResponse(saved);
    }

    /**
     * Lựa chọn Shipper tối ưu trong cùng Trụ sở dựa trên: 1. Ràng buộc bảo quản lạnh
     * (requiresColdChain -> ưu tiên tuyệt đối shipper có coldChainCapable = true) 2. Khoảng cách
     * Haversine gần nhất từ vị trí được phân công của Shipper (assignedLat, assignedLng) tới điểm
     * giao hàng.
     */
    public HubLocalShipper selectOptimalShipperForCargo(
            ContainerCargoManifestItem item, List<HubLocalShipper> hubShippers) {
        boolean needCold = Boolean.TRUE.equals(item.getRequiresColdChain());

        List<HubLocalShipper> eligible = hubShippers.stream()
                .filter(s -> !"OFF_DUTY".equalsIgnoreCase(s.getShiftStatus()))
                .filter(s -> !needCold || Boolean.TRUE.equals(s.getColdChainCapable()))
                .toList();

        List<HubLocalShipper> pool = eligible.isEmpty() ? hubShippers : eligible;

        return pool.stream()
                .min(Comparator.comparingDouble(s -> calculateHaversineKm(
                        item.getDeliveryLat(), item.getDeliveryLng(), s.getAssignedLat(), s.getAssignedLng())))
                .orElse(hubShippers.get(0));
    }

    public double calculateHaversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                        * Math.cos(Math.toRadians(lat2))
                        * Math.sin(dLng / 2)
                        * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    private double calculateProximityMatchScore(
            double distanceKm, HubLocalShipper shipper, ContainerCargoManifestItem item) {
        double base = Math.max(60.0, 99.5 - distanceKm * 8.5);
        double radius = shipper.getCoverageRadiusKm() != null ? shipper.getCoverageRadiusKm() : 2.5;
        if (distanceKm <= radius) {
            base = Math.min(99.8, base + 1.2);
        }
        if (Boolean.TRUE.equals(item.getRequiresColdChain()) && Boolean.TRUE.equals(shipper.getColdChainCapable())) {
            base = Math.min(99.8, base + 0.5);
        }
        return Math.round(base * 10.0) / 10.0;
    }

    @Transactional
    public ThirdPartyHandoverResponse updateHandoverStatus(
            String containerCode, ThirdPartyHandoverUpdateRequest request) {
        ThirdPartyHandover entity = handoverRepository
                .findByContainerCode(containerCode)
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));

        String nextStatus = request.getHandoverStatus().trim().toUpperCase();
        entity.setHandoverStatus(nextStatus);
        if (request.getDockGate() != null && !request.getDockGate().isBlank()) {
            entity.setDockGate(request.getDockGate().trim());
        }
        if (request.getEpodSignedBy() != null && !request.getEpodSignedBy().isBlank()) {
            entity.setEpodSignedBy(request.getEpodSignedBy().trim());
        }
        if (request.getEpodSignatureHash() != null
                && !request.getEpodSignatureHash().isBlank()) {
            entity.setEpodSignatureHash(request.getEpodSignatureHash().trim());
        } else if ("HANDED_OVER_EPOD".equals(nextStatus) && entity.getEpodSignatureHash() == null) {
            entity.setEpodSignatureHash(
                    "SHA256:" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        }

        entity.setUpdatedAt(Instant.now());
        if ("HANDED_OVER_EPOD".equals(nextStatus) || "SYNCED_3PL".equals(nextStatus)) {
            applyWebhookPayload(entity);
        }

        return toResponse(handoverRepository.save(entity));
    }

    @Transactional
    public ThirdPartyHandoverResponse syncWebhook(String containerCode) {
        ThirdPartyHandover entity = handoverRepository
                .findByContainerCode(containerCode)
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));

        applyWebhookPayload(entity);
        entity.setHandoverStatus("SYNCED_3PL");
        entity.setUpdatedAt(Instant.now());
        return toResponse(handoverRepository.save(entity));
    }

    private void applyWebhookPayload(ThirdPartyHandover entity) {
        Instant now = Instant.now();
        String payload = String.format(
                "{\"event\":\"CONTAINER_HANDOVER_UPDATE\",\"containerCode\":\"%s\",\"externalRef\":\"%s\",\"system\":\"%s\",\"dockGate\":\"%s\",\"status\":\"%s\",\"syncedAt\":\"%s\"}",
                entity.getContainerCode(),
                entity.getExternalTrackingRef(),
                entity.getExternalSystemName(),
                entity.getDockGate() != null ? entity.getDockGate() : "GATE_DEFAULT",
                entity.getHandoverStatus(),
                now);
        entity.setLastSyncStatus("SYNCED_3PL");
        entity.setLastSyncPayload(payload);
        entity.setLastSyncedAt(now);
    }

    private ThirdPartyHandoverResponse toResponse(ThirdPartyHandover e) {
        return handoverMapper.toResponse(e);
    }

    private LocalDistributionHubResponse toHubResponse(LocalDistributionHub h) {
        return handoverMapper.toHubResponse(h);
    }

    private HubLocalShipperResponse toShipperResponse(HubLocalShipper s) {
        return handoverMapper.toShipperResponse(s);
    }

    private ContainerCargoManifestItemResponse toManifestItemResponse(ContainerCargoManifestItem m) {
        return handoverMapper.toManifestItemResponse(m);
    }
}
