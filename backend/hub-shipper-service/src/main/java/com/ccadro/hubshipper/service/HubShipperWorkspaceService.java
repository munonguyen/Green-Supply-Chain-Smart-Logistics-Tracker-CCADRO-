package com.ccadro.hubshipper.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.ccadro.hubshipper.dto.HubAuthContext;
import com.ccadro.hubshipper.dto.request.AssignTaskRangeRequest;
import com.ccadro.hubshipper.dto.request.BatchPickupScanRequest;
import com.ccadro.hubshipper.dto.request.ConfirmCodRequest;
import com.ccadro.hubshipper.dto.request.ItemFieldActionRequest;
import com.ccadro.hubshipper.dto.request.RemitCodCashRequest;
import com.ccadro.hubshipper.dto.request.SettleShiftPodRequest;
import com.ccadro.hubshipper.dto.request.ShipperTelemetryUpdateRequest;
import com.ccadro.hubshipper.dto.request.SubmitPhotoPodRequest;
import com.ccadro.hubshipper.dto.request.UpdateShipperProfileRequest;
import com.ccadro.hubshipper.dto.request.VerifyShipperKycRequest;
import com.ccadro.hubshipper.dto.response.HubShipperWorkspaceResponse;
import com.ccadro.hubshipper.entity.ContainerCargoManifestItem;
import com.ccadro.hubshipper.entity.HubLocalShipper;
import com.ccadro.hubshipper.entity.HubShipperCodRemittance;
import com.ccadro.hubshipper.entity.HubShipperPolicy;
import com.ccadro.hubshipper.entity.HubShipperShiftSettlement;
import com.ccadro.hubshipper.entity.HubTaskRangeAssignment;
import com.ccadro.hubshipper.entity.LocalDistributionHub;
import com.ccadro.hubshipper.mapper.HubWorkspaceMapper;
import com.ccadro.hubshipper.repository.ContainerCargoManifestItemRepository;
import com.ccadro.hubshipper.repository.HubLocalShipperRepository;
import com.ccadro.hubshipper.repository.HubShipperCodRemittanceRepository;
import com.ccadro.hubshipper.repository.HubShipperPolicyRepository;
import com.ccadro.hubshipper.repository.HubShipperShiftSettlementRepository;
import com.ccadro.hubshipper.repository.HubTaskRangeAssignmentRepository;
import com.ccadro.hubshipper.repository.LocalDistributionHubRepository;
import com.ccadro.hubshipper.validation.HubIsolationValidator;
import com.ccadro.pagination.utils.TextSearchUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@Transactional(readOnly = true)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class HubShipperWorkspaceService {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter HH_MM_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private static final long BASE_STOP_FEE_VND = 38_000L;
    private static final long COLD_CHAIN_BONUS_VND = 22_000L;
    private static final long WEIGHT_SURCHARGE_PER_100KG_VND = 12_000L;
    private static final long DAILY_GEM_BONUS_VND = 120_000L;

    HubWorkflowLock workflowLock;
    HubInboundQuery inboundQuery;
    HubWorkspaceMapper workspaceMapper;
    LocalDistributionHubRepository hubRepository;
    HubShipperPolicyRepository policyRepository;
    HubLocalShipperRepository shipperRepository;
    ContainerCargoManifestItemRepository manifestItemRepository;
    HubTaskRangeAssignmentRepository rangeAssignmentRepository;
    HubShipperShiftSettlementRepository shiftSettlementRepository;
    HubShipperCodRemittanceRepository codRemittanceRepository;
    HubIsolationValidator hubIsolationValidator;
    HubShipperRealtimeBroadcaster realtimeBroadcaster;
    ObjectMapper objectMapper;

    public HubShipperWorkspaceService(
            HubWorkspaceMapper workspaceMapper,
            LocalDistributionHubRepository hubRepository,
            HubShipperPolicyRepository policyRepository,
            HubLocalShipperRepository shipperRepository,
            ContainerCargoManifestItemRepository manifestItemRepository,
            HubTaskRangeAssignmentRepository rangeAssignmentRepository) {
        this(
                workspaceMapper,
                hubRepository,
                policyRepository,
                shipperRepository,
                manifestItemRepository,
                rangeAssignmentRepository,
                null,
                null,
                new HubIsolationValidator(),
                null,
                new ObjectMapper(),
                null,
                null);
    }

    @Autowired
    public HubShipperWorkspaceService(
            HubWorkspaceMapper workspaceMapper,
            LocalDistributionHubRepository hubRepository,
            HubShipperPolicyRepository policyRepository,
            HubLocalShipperRepository shipperRepository,
            ContainerCargoManifestItemRepository manifestItemRepository,
            HubTaskRangeAssignmentRepository rangeAssignmentRepository,
            @Autowired(required = false) HubShipperShiftSettlementRepository shiftSettlementRepository,
            @Autowired(required = false) HubShipperCodRemittanceRepository codRemittanceRepository,
            @Autowired(required = false) HubIsolationValidator hubIsolationValidator,
            @Autowired(required = false) HubShipperRealtimeBroadcaster realtimeBroadcaster,
            @Autowired(required = false) ObjectMapper objectMapper,
            HubWorkflowLock workflowLock,
            HubInboundQuery inboundQuery) {
        this.inboundQuery = inboundQuery;
        this.workflowLock = workflowLock;
        this.workspaceMapper = workspaceMapper;
        this.hubRepository = hubRepository;
        this.policyRepository = policyRepository;
        this.shipperRepository = shipperRepository;
        this.manifestItemRepository = manifestItemRepository;
        this.rangeAssignmentRepository = rangeAssignmentRepository;
        this.shiftSettlementRepository = shiftSettlementRepository;
        this.codRemittanceRepository = codRemittanceRepository;
        this.hubIsolationValidator =
                hubIsolationValidator != null ? hubIsolationValidator : new HubIsolationValidator();
        this.realtimeBroadcaster = realtimeBroadcaster;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public SseEmitter subscribeWorkspaceStream(String requestedHubCode, HubAuthContext authContext) {
        hubIsolationValidator.validateHubReadIsolation(authContext, requestedHubCode);
        if (realtimeBroadcaster == null) {
            return new SseEmitter(0L);
        }
        return realtimeBroadcaster.subscribe(authContext, requestedHubCode);
    }

    public HubShipperWorkspaceResponse getIsolatedWorkspace(
            String username, String requestedHubCode, String shipperCode) {
        return getIsolatedWorkspace(username, requestedHubCode, shipperCode, null);
    }

    public HubShipperWorkspaceResponse getIsolatedWorkspace(
            String username, String requestedHubCode, String shipperCode, HubAuthContext authContext) {
        return getIsolatedWorkspace(username, requestedHubCode, shipperCode, null, false, authContext);
    }

    public HubShipperWorkspaceResponse getIsolatedWorkspace(
            String username,
            String requestedHubCode,
            String shipperCode,
            String q,
            boolean includeDeleted,
            HubAuthContext authContext) {
        hubIsolationValidator.validateHubReadIsolation(authContext, requestedHubCode);
        String effectiveUsername = authContext.username();
        String effectiveShipperCode = (authContext.assignedShipperCode() != null
                        && !authContext.assignedShipperCode().isBlank())
                ? authContext.assignedShipperCode()
                : shipperCode;

        HubLocalShipper matchedShipper = null;
        if (effectiveShipperCode != null && !effectiveShipperCode.isBlank()) {
            matchedShipper = shipperRepository
                    .findByShipperCode(effectiveShipperCode.trim())
                    .orElse(null);
        }
        if (matchedShipper == null && effectiveUsername != null && !effectiveUsername.isBlank()) {
            matchedShipper = shipperRepository
                    .findFirstByAccountUsernameIgnoreCase(effectiveUsername.trim())
                    .orElse(null);
        }

        String authBoundHub = (authContext.isAuthenticated()
                        && !authContext.isAdmin()
                        && authContext.assignedHubCode() != null
                        && !authContext.assignedHubCode().isBlank())
                ? authContext.assignedHubCode().trim()
                : null;

        String resolvedHubCode = authBoundHub != null
                ? authBoundHub
                : ((requestedHubCode != null && !requestedHubCode.isBlank())
                        ? requestedHubCode.trim()
                        : (matchedShipper != null ? matchedShipper.getHubCode() : "HUB-DINHBANG-BN"));

        LocalDistributionHub hub = hubRepository
                .findByHubCode(resolvedHubCode)
                .orElseThrow(
                        () -> new IllegalArgumentException("Không tìm thấy Trụ sở được chỉ định: " + resolvedHubCode));

        String finalHubCode = hub.getHubCode();
        HubShipperPolicy policy = policyRepository.findByHubCode(finalHubCode).orElse(null);
        List<HubLocalShipper> hubShippers = shipperRepository.findByHubCodeOrderByShipperCodeAsc(finalHubCode);

        HubLocalShipper activeShipper =
                matchedShipper != null && finalHubCode.equalsIgnoreCase(matchedShipper.getHubCode())
                        ? matchedShipper
                        : (hubShippers.isEmpty() ? null : hubShippers.get(0));

        hubIsolationValidator.validateShipperHubLink(authContext, matchedShipper, finalHubCode);

        List<HubTaskRangeAssignment> rangeAssignments =
                rangeAssignmentRepository.findByHubCodeOrderByAssignedAtDesc(finalHubCode);
        List<ContainerCargoManifestItem> manifestItems =
                manifestItemRepository.findByHubCodeOrderByItemCodeAsc(finalHubCode);
        List<HubShipperShiftSettlement> shiftSettlements = shiftSettlementRepository != null
                ? shiftSettlementRepository.findByHubCodeOrderBySettledAtDesc(finalHubCode)
                : List.of();
        List<HubShipperCodRemittance> codRemittances = codRemittanceRepository != null
                ? codRemittanceRepository.findByHubCodeOrderByRemittedAtDesc(finalHubCode)
                : List.of();

        if (authContext.isAuthenticated() && authContext.isShipperScoped() && activeShipper != null) {
            final String myShipperCode = activeShipper.getShipperCode();
            rangeAssignments = rangeAssignments.stream()
                    .filter(r -> myShipperCode.equalsIgnoreCase(r.getShipperCode()))
                    .toList();
            manifestItems = manifestItems.stream()
                    .filter(m -> myShipperCode.equalsIgnoreCase(m.getAssignedShipperCode()))
                    .toList();
            shiftSettlements = shiftSettlements.stream()
                    .filter(s -> myShipperCode.equalsIgnoreCase(s.getShipperCode()))
                    .toList();
            codRemittances = codRemittances.stream()
                    .filter(c -> myShipperCode.equalsIgnoreCase(c.getShipperCode()))
                    .toList();
        }

        manifestItems = manifestItems.stream()
                .filter(m -> includeDeleted || !Boolean.TRUE.equals(m.getIsDeleted()))
                .toList();

        manifestItems = TextSearchUtils.filterAndRank(
                manifestItems,
                q,
                m -> List.of(
                        new TextSearchUtils.WeightedField(m.getItemCode(), 5.0),
                        new TextSearchUtils.WeightedField(m.getCargoName(), 4.5),
                        new TextSearchUtils.WeightedField(m.getConsigneeName(), 4.0),
                        new TextSearchUtils.WeightedField(m.getDeliveryAddress(), 3.0),
                        new TextSearchUtils.WeightedField(m.getDeliveryZoneName(), 3.0),
                        new TextSearchUtils.WeightedField(m.getAssignedShipperCode(), 3.5),
                        new TextSearchUtils.WeightedField(m.getAssignedShipperName(), 3.5),
                        new TextSearchUtils.WeightedField(m.getSenderName(), 3.0),
                        new TextSearchUtils.WeightedField(m.getContainerCode(), 3.0)));

        if (authContext.isShipperScoped() && activeShipper != null) hubShippers = List.of(activeShipper);
        var response = workspaceMapper.workspace(
                finalHubCode,
                hub,
                policy,
                activeShipper,
                hubShippers,
                rangeAssignments,
                manifestItems,
                shiftSettlements,
                codRemittances);
        response.setIncomingHandovers(
                authContext.isShipperScoped() || inboundQuery == null ? List.of() : inboundQuery.forHub(finalHubCode));
        return response;
    }

    /** Điểm danh nhận ca làm việc đầu ngày tại Bưu cục (SPX Station Check-in). */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubLocalShipper checkInHubShift(String shipperCode, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.shipper(shipperCode);
        HubLocalShipper shipper = shipperRepository
                .findByShipperCode(shipperCode.trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + shipperCode));
        hubIsolationValidator.validateShipperProfileEditAccess(authContext, shipper);

        if (shipper.getShiftCheckedInAt() != null && shipper.getShiftEndedAt() == null) return shipper;
        if (shipper.getShiftEndedAt() != null
                && shipper.getShiftEndedAt().atZone(VN_ZONE).toLocalDate().equals(LocalDate.now(VN_ZONE)))
            throw new IllegalArgumentException("MVP hỗ trợ một ca/ngày; ca hôm nay đã kết thúc");
        if (Objects.requireNonNullElse(shipper.getCodHoldingVnd(), 0L) > 0)
            throw new IllegalArgumentException("Cần đối soát COD trước khi mở ca mới");
        Instant now = Instant.now();
        long inTransit =
                countShipperItemsByStatus(shipper.getHubCode(), shipper.getShipperCode(), Set.of("OUT_FOR_DELIVERY"));
        shipper.setShiftCheckedInAt(now);
        shipper.setShiftEndedAt(null);
        shipper.setShiftStatus(inTransit > 0 ? "ON_DELIVERY" : "AVAILABLE");
        shipper.setLastTelemetryAt(now);
        shipper.setUpdatedAt(now);
        HubLocalShipper saved = shipperRepository.save(shipper);
        emitRealtime(saved.getHubCode(), saved.getShipperCode(), "HUB_SHIFT_CHECKED_IN", saved.getShipperCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubTaskRangeAssignment assignTaskByCodeRange(AssignTaskRangeRequest request) {
        return assignTaskByCodeRange(request, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubTaskRangeAssignment assignTaskByCodeRange(AssignTaskRangeRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.hub(request.getHubCode());
        String hubCode = request.getHubCode().trim();
        hubIsolationValidator.validateManagerRangeAuthority(authContext, hubCode);
        HubLocalShipper shipper = shipperRepository
                .findForAssignment(request.getShipperCode().trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + request.getShipperCode()));
        hubIsolationValidator.validateShipperBelongsToHub(hubCode, shipper);

        String fromCode = request.getFromItemCode().trim().toUpperCase(Locale.ROOT);
        String toCode = request.getToItemCode().trim().toUpperCase(Locale.ROOT);
        if (fromCode.compareTo(toCode) > 0) {
            String tmp = fromCode;
            fromCode = toCode;
            toCode = tmp;
        }

        final String startCode = fromCode;
        final String endCode = toCode;

        List<ContainerCargoManifestItem> hubItems =
                manifestItemRepository.findRangeForAssignment(hubCode, startCode, endCode);

        List<ContainerCargoManifestItem> itemsInRange = hubItems.stream()
                .filter(i -> !Boolean.TRUE.equals(i.getIsDeleted()))
                .filter(i -> {
                    String code = i.getItemCode().toUpperCase(Locale.ROOT);
                    return code.compareTo(startCode) >= 0 && code.compareTo(endCode) <= 0;
                })
                .toList();

        if (itemsInRange.isEmpty()) {
            throw new IllegalArgumentException("Không có kiện hàng nào nằm trong dải mã từ "
                    + startCode
                    + " tới "
                    + endCode
                    + " tại Trụ sở "
                    + hubCode);
        }

        if (itemsInRange.stream()
                .anyMatch(i -> !"AT_HUB".equals(i.getDispatchStatus()) || i.getAssignedShipperCode() != null))
            throw new IllegalArgumentException("Chỉ phân công kiện đã nhận thực tế tại hub và chưa có shipper");
        double addedWeight = itemsInRange.stream()
                .mapToDouble(i -> i.getWeightKg() == null ? 0 : i.getWeightKg())
                .sum();
        if (!"AVAILABLE".equals(shipper.getShiftStatus())
                || shipper.getCurrentLoadKg() + addedWeight > shipper.getMaxCapacityKg())
            throw new IllegalArgumentException("Shipper không sẵn sàng hoặc vượt tải trọng");
        if (!Boolean.TRUE.equals(shipper.getColdChainCapable())
                && itemsInRange.stream().anyMatch(i -> Boolean.TRUE.equals(i.getRequiresColdChain())))
            throw new IllegalArgumentException("Shipper không đủ điều kiện chuỗi lạnh");
        Instant now = Instant.now();
        double totalWeight = 0.0;

        for (ContainerCargoManifestItem item : itemsInRange) {
            double distKm = calculateHaversineKm(
                    item.getDeliveryLat(), item.getDeliveryLng(), shipper.getAssignedLat(), shipper.getAssignedLng());
            double roundedKm = Math.round(distKm * 100.0) / 100.0;
            item.setAssignedShipperCode(shipper.getShipperCode());
            item.setAssignedShipperName(shipper.getFullName());
            item.setDispatchStatus("ASSIGNED_TO_SHIPPER");
            item.setProximityDistanceKm(roundedKm);
            item.setMatchScore(Math.min(99.8, Math.round((99.4 - roundedKm * 8.0) * 10.0) / 10.0));
            item.setDispatchReason(String.format(
                    Locale.US,
                    "Giao theo dải mã %s -> %s • Cách vị trí phân công %.2f km (%s)",
                    startCode,
                    endCode,
                    roundedKm,
                    shipper.getAssignedZoneName()));
            item.setTrackingHistoryJson(appendTimelineStep(
                    item.getTrackingHistoryJson(),
                    "ASSIGNED_TO_SHIPPER",
                    "Giao dải mã " + startCode + " -> " + endCode + " cho " + shipper.getFullName()));
            item.setAssignedAt(now);
            item.setUpdatedAt(now);
            totalWeight += (item.getWeightKg() != null ? item.getWeightKg() : 0.0);
        }
        manifestItemRepository.saveAll(itemsInRange);

        shipper.setAssignedCodeRangeFrom(startCode);
        shipper.setAssignedCodeRangeTo(endCode);
        shipper.setActiveItemCount(shipper.getActiveItemCount() + itemsInRange.size());
        shipper.setCurrentLoadKg(shipper.getCurrentLoadKg() + totalWeight);
        shipper.setUpdatedAt(now);
        shipperRepository.save(shipper);

        HubTaskRangeAssignment batch = HubTaskRangeAssignment.builder()
                .batchCode(
                        "BATCH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT))
                .hubCode(hubCode)
                .shipperCode(shipper.getShipperCode())
                .shipperName(shipper.getFullName())
                .fromItemCode(startCode)
                .toItemCode(endCode)
                .totalItems(itemsInRange.size())
                .totalWeightKg(totalWeight)
                .assignedZoneScope(
                        shipper.getTodayDeliveryScope() != null
                                ? shipper.getTodayDeliveryScope()
                                : shipper.getAssignedZoneName())
                .batchStatus("ACTIVE_IN_SHIFT")
                .assignedBy(
                        request.getAssignedBy() != null
                                        && !request.getAssignedBy().isBlank()
                                ? request.getAssignedBy().trim()
                                : "HUB_DISPATCH_SUPERVISOR")
                .assignedAt(now)
                .build();

        HubTaskRangeAssignment savedBatch = rangeAssignmentRepository.save(batch);
        emitRealtime(hubCode, shipper.getShipperCode(), "RANGE_ASSIGNED", savedBatch.getBatchCode());
        return savedBatch;
    }

    /** Quét nhận tải xuất trạm hàng loạt tại Bưu cục (SPX Inbound/Outbound Load Scan). */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<ContainerCargoManifestItem> batchPickupItems(
            BatchPickupScanRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.items(request.getItemCodes());
        hubIsolationValidator.requireAuthenticatedContext(authContext);
        String condition = hasText(request.getPackageCondition())
                ? request.getPackageCondition().trim().toUpperCase(Locale.ROOT)
                : "INTACT";
        if ("DAMAGED".equals(condition)) {
            throw new IllegalArgumentException(
                    "Kiện hàng bị rách/vỡ ngoại quan tại Bưu cục — không được nhận tải xuất trạm, hãy bàn"
                            + " giao lại Thủ kho xử lý!");
        }

        List<ContainerCargoManifestItem> updatedItems = new ArrayList<>();
        Set<String> touchedShippers = new LinkedHashSet<>();
        Instant now = Instant.now();

        for (String rawCode : request.getItemCodes()) {
            if (rawCode == null || rawCode.isBlank()) continue;
            ContainerCargoManifestItem item = manifestItemRepository
                    .findByItemCode(rawCode.trim().toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy mã kiện: " + rawCode));
            hubIsolationValidator.validatePhotoPodMutationAccess(authContext, item);
            requireActiveShift(item.getAssignedShipperCode());
            if ("OUT_FOR_DELIVERY".equals(item.getDispatchStatus())) {
                updatedItems.add(item);
                continue;
            }
            if (!"ASSIGNED_TO_SHIPPER".equals(item.getDispatchStatus()))
                throw new IllegalArgumentException("Chỉ nhận tải kiện đã được phân công");
            int maxAtt = item.getMaxDeliveryAttempts() != null ? item.getMaxDeliveryAttempts() : 3;
            int nextAtt =
                    Math.min(maxAtt, (item.getDeliveryAttemptCount() != null ? item.getDeliveryAttemptCount() : 0) + 1);
            item.setDeliveryAttemptCount(nextAtt);
            item.setPackageCondition(condition);
            if ((item.getCodAmountVnd() != null && item.getCodAmountVnd() > 0)
                    && (item.getCodStatus() == null || "NONE".equalsIgnoreCase(item.getCodStatus()))) {
                item.setCodStatus("PENDING");
            }
            item.setDispatchStatus("OUT_FOR_DELIVERY");
            item.setTrackingHistoryJson(appendTimelineStep(
                    item.getTrackingHistoryJson(),
                    "OUT_FOR_DELIVERY",
                    "Quét mã nhận tải xuất trạm (SPX Batch Pickup • Lần phát "
                            + nextAtt
                            + "/"
                            + maxAtt
                            + " • Ngoại quan: "
                            + condition
                            + ")"));
            item.setUpdatedAt(now);
            updatedItems.add(item);
            if (hasText(item.getAssignedShipperCode())) {
                touchedShippers.add(item.getAssignedShipperCode());
            }
        }

        if (!updatedItems.isEmpty()) {
            manifestItemRepository.saveAll(updatedItems);
        }

        for (String sCode : touchedShippers) {
            shipperRepository.findByShipperCode(sCode).ifPresent(shipper -> {
                if (shipper.getShiftCheckedInAt() == null) {
                    shipper.setShiftCheckedInAt(now);
                }
                shipper.setShiftEndedAt(null);
                shipper.setShiftStatus("ON_DELIVERY");
                shipper.setLastTelemetryAt(now);
                shipper.setUpdatedAt(now);
                shipperRepository.save(shipper);
                emitRealtime(shipper.getHubCode(), sCode, "BATCH_PICKUP_OUT_FOR_DELIVERY", sCode);
            });
        }
        return updatedItems;
    }

    /**
     * Thực thi đầy đủ thao tác nghiệp vụ hiện trường chuẩn SPX Express vào MySQL: PICKUP_DEPART,
     * LOG_CALL, CHECKIN_ARRIVAL, REPORT_ON_HOLD / REPORT_NDR, REPORT_RETURN_TO_HUB, SCAN_HUB_RETURN,
     * RETRY_NDR
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ContainerCargoManifestItem executeItemFieldAction(
            String itemCode, ItemFieldActionRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.items(List.of(itemCode));
        hubIsolationValidator.requireAuthenticatedContext(authContext);
        ContainerCargoManifestItem item = manifestItemRepository
                .findByItemCode(itemCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy mã kiện hàng: " + itemCode));
        hubIsolationValidator.validatePhotoPodMutationAccess(authContext, item);

        String action = request.getAction().trim().toUpperCase(Locale.ROOT);
        Instant now = Instant.now();
        int maxAtt = item.getMaxDeliveryAttempts() != null ? item.getMaxDeliveryAttempts() : 3;

        if ("DELIVERED_POD".equals(item.getDispatchStatus()))
            throw new IllegalArgumentException("POD đã chốt; không được thay đổi qua field-action");
        switch (action) {
            case "PICKUP_DEPART" -> {
                requireActiveShift(item.getAssignedShipperCode());
                if ("OUT_FOR_DELIVERY".equals(item.getDispatchStatus())) return item;
                if (!"ASSIGNED_TO_SHIPPER".equals(item.getDispatchStatus()))
                    throw new IllegalArgumentException("Chỉ xuất trạm kiện đã được phân công");
                String cond = hasText(request.getPackageCondition())
                        ? request.getPackageCondition().trim().toUpperCase(Locale.ROOT)
                        : "INTACT";
                if ("DAMAGED".equals(cond)) {
                    throw new IllegalArgumentException(
                            "Phát hiện kiện hàng rách/móp nặng tại Bưu cục — không nhận tải lên xe, vui lòng bàn"
                                    + " giao Thủ kho lập biên bản!");
                }
                int nextAtt = Math.min(
                        maxAtt, (item.getDeliveryAttemptCount() != null ? item.getDeliveryAttemptCount() : 0) + 1);
                item.setDeliveryAttemptCount(nextAtt);
                item.setPackageCondition(cond);
                if ((item.getCodAmountVnd() != null && item.getCodAmountVnd() > 0)
                        && (item.getCodStatus() == null || "NONE".equalsIgnoreCase(item.getCodStatus()))) {
                    item.setCodStatus("PENDING");
                }
                item.setDispatchStatus("OUT_FOR_DELIVERY");
                item.setTrackingHistoryJson(appendTimelineStep(
                        item.getTrackingHistoryJson(),
                        "OUT_FOR_DELIVERY",
                        "Đã kiểm ngoại quan ("
                                + cond
                                + ") & quét nhận tải xuất trạm • Lần phát "
                                + nextAtt
                                + "/"
                                + maxAtt));
                syncShipperShiftAndGpsAfterMutation(item.getAssignedShipperCode(), null, null, true, now);
            }
            case "LOG_CALL" -> {
                if (!"OUT_FOR_DELIVERY".equals(item.getDispatchStatus()))
                    throw new IllegalArgumentException("Chỉ ghi cuộc gọi cho kiện đang giao");
                int calls = (item.getCallAttemptsCount() != null ? item.getCallAttemptsCount() : 0) + 1;
                item.setCallAttemptsCount(calls);
                item.setLastCalledAt(now);
                item.setTrackingHistoryJson(appendTimelineStep(
                        item.getTrackingHistoryJson(),
                        "CUSTOMER_CALLED",
                        "Gọi điện liên hệ người nhận trên ứng dụng SPX (Cuộc gọi #"
                                + calls
                                + " tới "
                                + item.getConsigneePhone()
                                + ")"));
            }
            case "CHECKIN_ARRIVAL" -> {
                if (!"OUT_FOR_DELIVERY".equalsIgnoreCase(item.getDispatchStatus())) {
                    throw new IllegalArgumentException(
                            "Phải quét nhận kiện xuất trạm (OUT_FOR_DELIVERY) trước khi Check-in tới điểm giao.");
                }
                if (request.getCurrentLat() == null
                        || request.getCurrentLng() == null
                        || !Double.isFinite(request.getCurrentLat())
                        || !Double.isFinite(request.getCurrentLng())
                        || Math.abs(request.getCurrentLat()) > 90
                        || Math.abs(request.getCurrentLng()) > 180
                        || item.getDeliveryLat() == null
                        || item.getDeliveryLng() == null
                        || calculateHaversineKm(
                                        request.getCurrentLat(),
                                        request.getCurrentLng(),
                                        item.getDeliveryLat(),
                                        item.getDeliveryLng())
                                > 0.035)
                    throw new IllegalArgumentException("Cần tọa độ khai báo hợp lệ trong 35 m điểm giao");
                if (!Boolean.TRUE.equals(item.getArrivedAtStop())) {
                    item.setArrivedAtStop(true);
                    item.setArrivedAt(now);
                    item.setTrackingHistoryJson(appendTimelineStep(
                            item.getTrackingHistoryJson(),
                            "ARRIVED_AT_STOP",
                            "Check-in tọa độ khai báo tại điểm giao " + item.getConsigneeName()));
                }
                Double targetLat = request.getCurrentLat() != null ? request.getCurrentLat() : item.getDeliveryLat();
                Double targetLng = request.getCurrentLng() != null ? request.getCurrentLng() : item.getDeliveryLng();
                syncShipperShiftAndGpsAfterMutation(item.getAssignedShipperCode(), targetLat, targetLng, true, now);
            }
            case "REPORT_ON_HOLD", "REPORT_NDR" -> {
                if (!"OUT_FOR_DELIVERY".equalsIgnoreCase(item.getDispatchStatus())) {
                    throw new IllegalArgumentException(
                            "Chỉ được cập nhật Giữ hàng (On-Hold) cho kiện đang đi giao (OUT_FOR_DELIVERY).");
                }
                String reason =
                        hasText(request.getReason()) ? request.getReason().trim() : "Khách bận hẹn giao lại ca kế tiếp";
                int calls = item.getCallAttemptsCount() != null ? item.getCallAttemptsCount() : 0;
                if (reason.toLowerCase(Locale.ROOT).contains("không liên lạc") && calls < 3) {
                    throw new IllegalArgumentException(
                            "Quy chuẩn SPX: Lý do 'Không liên lạc được người nhận' bắt buộc phải thực hiện tối"
                                    + " thiểu 03 cuộc gọi trên ứng dụng (hiện mới gọi "
                                    + calls
                                    + "/3 cuộc)!");
                }
                int currentAttempt = item.getDeliveryAttemptCount() != null && item.getDeliveryAttemptCount() > 0
                        ? item.getDeliveryAttemptCount()
                        : 1;
                item.setNdrCount((item.getNdrCount() != null ? item.getNdrCount() : 0) + 1);
                item.setNdrReason(reason);
                item.setLastNdrAt(now);
                if (hasText(request.getEvidenceImageUrl())) {
                    item.setExceptionEvidenceUrl(request.getEvidenceImageUrl().trim());
                }

                // SPX 3-Attempt Escalation Rule: >= maxAttempts automatically converts to RETURN_PENDING
                // (Hoàn hàng)
                if (currentAttempt >= maxAtt) {
                    item.setDispatchStatus("RETURN_PENDING");
                    item.setExceptionType("RETURN_TO_HUB");
                    if (item.getCodAmountVnd() != null && item.getCodAmountVnd() > 0) {
                        item.setCodStatus("VOID_RETURNED");
                    }
                    item.setSlaWindow("Hết " + maxAtt + " lần phát — Bắt buộc quét hoàn kho Bưu cục");
                    item.setTrackingHistoryJson(appendTimelineStep(
                            item.getTrackingHistoryJson(),
                            "RETURN_PENDING",
                            "Vượt quá "
                                    + maxAtt
                                    + " lần phát ("
                                    + reason
                                    + ") — Chuyển sang Chờ hoàn về Bưu cục (RTS)"));
                } else {
                    item.setDispatchStatus("NDR_RESCHEDULED");
                    item.setExceptionType("ON_HOLD");
                    item.setSlaWindow("Giữ hàng On-Hold (Lần "
                            + currentAttempt
                            + "/"
                            + maxAtt
                            + ") — Chờ phát lại / Mang về Hub");
                    item.setTrackingHistoryJson(appendTimelineStep(
                            item.getTrackingHistoryJson(),
                            "NDR_RESCHEDULED",
                            "Sự cố NDR / Hẹn lại (On-Hold lần " + currentAttempt + "/" + maxAtt + "): " + reason));
                }
            }
            case "REPORT_RETURN_TO_HUB" -> {
                if (!"OUT_FOR_DELIVERY".equalsIgnoreCase(item.getDispatchStatus())
                        && !"NDR_RESCHEDULED".equalsIgnoreCase(item.getDispatchStatus())) {
                    throw new IllegalArgumentException(
                            "Chỉ kiện đang đi giao hoặc On-Hold mới được chuyển sang Hoàn hàng (RTS).");
                }
                String reason = hasText(request.getReason())
                        ? request.getReason().trim()
                        : "Người nhận từ chối nhận hàng / Yêu cầu hoàn trả người gửi";
                item.setDispatchStatus("RETURN_PENDING");
                item.setExceptionType("RETURN_TO_HUB");
                item.setNdrCount((item.getNdrCount() != null ? item.getNdrCount() : 0) + 1);
                item.setNdrReason(reason);
                item.setLastNdrAt(now);
                if (hasText(request.getEvidenceImageUrl())) {
                    item.setExceptionEvidenceUrl(request.getEvidenceImageUrl().trim());
                }
                if (item.getCodAmountVnd() != null && item.getCodAmountVnd() > 0) {
                    item.setCodStatus("VOID_RETURNED");
                }
                item.setSlaWindow("Chờ quét trả hàng hoàn tại Bưu cục");
                item.setTrackingHistoryJson(appendTimelineStep(
                        item.getTrackingHistoryJson(),
                        "RETURN_PENDING",
                        "Chuyển trạng thái Hoàn hàng (RTS): "
                                + reason
                                + " — Phải mang về quét trả Thủ kho Bưu cục cuối ca"));
            }
            case "SCAN_HUB_RETURN" -> {
                hubIsolationValidator.validateManagerItemAccess(authContext, item, "xác nhận nhận hàng hoàn");
                if (!"RETURN_PENDING".equalsIgnoreCase(item.getDispatchStatus())
                        && !"NDR_RESCHEDULED".equalsIgnoreCase(item.getDispatchStatus())) {
                    throw new IllegalArgumentException(
                            "Chỉ kiện Hàng Giữ (On-Hold) hoặc Chờ Hoàn (RETURN_PENDING) mới cần quét bàn giao trả"
                                    + " kho Bưu cục.");
                }
                String receiver = authContext.username();
                item.setDispatchStatus("RETURNED_TO_HUB");
                item.setReturnedToHubAt(now);
                item.setHubReturnReceivedBy(receiver);
                item.setSlaWindow("Đã quét trả kho Bưu cục (" + receiver + ")");
                item.setTrackingHistoryJson(appendTimelineStep(
                        item.getTrackingHistoryJson(),
                        "RETURNED_TO_HUB",
                        "Shipper đã quét mã bàn giao trả kiện cho "
                                + receiver
                                + " — Hoàn tất trách nhiệm giữ hàng trong ca"));
            }
            case "RETRY_NDR" -> {
                requireActiveShift(item.getAssignedShipperCode());
                if (Objects.requireNonNullElse(item.getDeliveryAttemptCount(), 0) >= maxAtt)
                    throw new IllegalArgumentException("Đã hết số lần giao; phải trả hub");
                item.setArrivedAtStop(false);
                item.setArrivedAt(null);
                item.setCallAttemptsCount(0);
                if (!"NDR_RESCHEDULED".equalsIgnoreCase(item.getDispatchStatus())) {
                    throw new IllegalArgumentException(
                            "Chỉ kiện đang ở trạng thái Giữ hàng (On-Hold) mới được mở giao lại trong ca.");
                }
                int nextAtt = Math.min(
                        maxAtt, (item.getDeliveryAttemptCount() != null ? item.getDeliveryAttemptCount() : 1) + 1);
                item.setDeliveryAttemptCount(nextAtt);
                item.setDispatchStatus("OUT_FOR_DELIVERY");
                item.setExceptionType(null);
                item.setSlaWindow("Đang giao lại lần " + nextAtt + "/" + maxAtt + " trong ca");
                item.setTrackingHistoryJson(appendTimelineStep(
                        item.getTrackingHistoryJson(),
                        "OUT_FOR_DELIVERY",
                        "Khách xác nhận nhận hàng — Mở lại lộ trình giao kiện (Lần phát "
                                + nextAtt
                                + "/"
                                + maxAtt
                                + ")"));
                syncShipperShiftAndGpsAfterMutation(item.getAssignedShipperCode(), null, null, true, now);
            }
            default -> throw new IllegalArgumentException("Thao tác hiện trường không hợp lệ: " + action);
        }

        item.setUpdatedAt(now);
        ContainerCargoManifestItem saved = manifestItemRepository.save(item);

        if (Set.of("REPORT_ON_HOLD", "REPORT_NDR", "REPORT_RETURN_TO_HUB", "SCAN_HUB_RETURN")
                        .contains(action)
                && hasText(saved.getAssignedShipperCode())) {
            recomputeShipperShiftAfterStopCompletion(
                    saved.getHubCode(), saved.getAssignedShipperCode(), null, null, now);
        }
        emitRealtime(saved.getHubCode(), saved.getAssignedShipperCode(), "ITEM_FIELD_" + action, saved.getItemCode());
        return saved;
    }

    /**
     * Hoàn tất giao hàng (Photo POD + Thu hộ COD Tiền mặt/QR Động SPX + OTP/Chữ ký + Nhiệt độ Chuỗi
     * lạnh).
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ContainerCargoManifestItem submitItemTrackingAndPhotoPod(String itemCode, SubmitPhotoPodRequest request) {
        return submitItemTrackingAndPhotoPod(itemCode, request, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ContainerCargoManifestItem submitItemTrackingAndPhotoPod(
            String itemCode, SubmitPhotoPodRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.items(List.of(itemCode));
        hubIsolationValidator.requireAuthenticatedContext(authContext);
        ContainerCargoManifestItem item = manifestItemRepository
                .findByItemCode(itemCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy mã kiện hàng: " + itemCode));
        hubIsolationValidator.validatePhotoPodMutationAccess(authContext, item);

        String nextStatus = request.getDispatchStatus().trim().toUpperCase(Locale.ROOT);
        if ("DELIVERED_POD".equalsIgnoreCase(item.getDispatchStatus())) {
            String originalMethod = "REMITTED".equals(item.getCodStatus())
                    ? "COLLECTED_CASH"
                    : "QR_PENDING_CONFIRMATION".equals(item.getCodStatus()) ? "COLLECTED_QR" : item.getCodStatus();
            if (!"DELIVERED_POD".equals(nextStatus)
                    || (hasText(request.getCodCollectionMethod())
                            && !request.getCodCollectionMethod().equalsIgnoreCase(originalMethod))
                    || (hasText(request.getProofImageUrl())
                            && !request.getProofImageUrl().equals(item.getProofImageUrl()))
                    || (hasText(request.getRecipientPodName())
                            && !request.getRecipientPodName().equals(item.getRecipientPodName())))
                throw new IllegalArgumentException(
                        "POD đã chốt; không được sửa trạng thái, người nhận hoặc phương thức COD");
            return item;
        }
        if (!"DELIVERED_POD".equals(nextStatus))
            throw new IllegalArgumentException("Dùng field-action cho xuất trạm, giữ hàng và hoàn hàng");
        if (!"OUT_FOR_DELIVERY".equals(item.getDispatchStatus()) || !Boolean.TRUE.equals(item.getArrivedAtStop()))
            throw new IllegalArgumentException("Phải xuất trạm và check-in điểm giao trước khi nộp POD");
        if (!hasText(request.getRecipientPodName())) throw new IllegalArgumentException("Nhập tên người nhận thực tế");
        if (hasText(item.getRecipientOtpCode()) && !item.getRecipientOtpCode().equals(request.getRecipientOtpInput()))
            throw new IllegalArgumentException("Cần OTP đúng của người nhận");

        Optional<HubShipperPolicy> policyOpt = policyRepository.findByHubCode(item.getHubCode());
        boolean requirePhoto =
                policyOpt.map(p -> Boolean.TRUE.equals(p.getRequirePhotoPod())).orElse(true);

        String nextPhotoUrl = (request.getProofImageUrl() != null
                        && !request.getProofImageUrl().isBlank())
                ? request.getProofImageUrl().trim()
                : item.getProofImageUrl();

        hubIsolationValidator.validatePodTransitionAndEvidence(item, nextStatus, requirePhoto, nextPhotoUrl);

        if (hasText(request.getRecipientOtpInput())
                && hasText(item.getRecipientOtpCode())
                && !item.getRecipientOtpCode()
                        .trim()
                        .equalsIgnoreCase(request.getRecipientOtpInput().trim())) {
            throw new IllegalArgumentException(
                    "Mã OTP xác nhận của người nhận không khớp (vui lòng đối chiếu lại mã OTP 4 số trên ứng"
                            + " dụng khách hàng)!");
        }

        Instant now = Instant.now();
        boolean wasAlreadyDelivered = "DELIVERED_POD".equalsIgnoreCase(item.getDispatchStatus());

        item.setDispatchStatus(nextStatus);
        if (nextPhotoUrl != null && !nextPhotoUrl.isBlank()) {
            item.setProofImageUrl(nextPhotoUrl);
            item.setProofUploadedAt(now);
        }
        if (hasText(request.getProofImageCaption())) {
            item.setProofImageCaption(request.getProofImageCaption().trim());
        }
        if (hasText(request.getRecipientPodName())) {
            item.setRecipientPodName(request.getRecipientPodName().trim());
        }
        if (hasText(request.getHandoverMethod())) {
            item.setHandoverMethod(request.getHandoverMethod().trim().toUpperCase(Locale.ROOT));
        }
        if (request.getMeasuredTempC() != null) {
            item.setMeasuredTempC(request.getMeasuredTempC());
        }
        if (hasText(request.getPodSignatureNote())) {
            item.setPodSignatureNote(request.getPodSignatureNote().trim());
        }

        long codAmt = item.getCodAmountVnd() != null ? item.getCodAmountVnd() : 0L;
        String resolvedCodMethod = "NONE";
        if ("DELIVERED_POD".equals(nextStatus) && codAmt > 0) {
            resolvedCodMethod = hasText(request.getCodCollectionMethod())
                    ? request.getCodCollectionMethod().trim().toUpperCase(Locale.ROOT)
                    : "";
            if (!Set.of("COLLECTED_CASH", "COLLECTED_QR").contains(resolvedCodMethod))
                throw new IllegalArgumentException("Chọn rõ COD tiền mặt hoặc QR, không tự mặc định");
            item.setCodStatus("COLLECTED_QR".equals(resolvedCodMethod) ? "QR_PENDING_CONFIRMATION" : "COLLECTED_CASH");
        }

        if ("DELIVERED_POD".equals(nextStatus)) {
            item.setArrivedAtStop(true);
            if (item.getArrivedAt() == null) {
                item.setArrivedAt(now);
            }
            if (item.getDeliveryAttemptCount() == null || item.getDeliveryAttemptCount() == 0) {
                item.setDeliveryAttemptCount(1);
            }
            item.setDeliveredAt(now);
            if (!hasText(item.getRecipientPodName())) {
                item.setRecipientPodName(item.getConsigneeName() + " (Đã ký nhận & chụp ảnh POD)");
            }
            String tempInfo = item.getMeasuredTempC() != null ? " • Nhiệt độ " + item.getMeasuredTempC() + "°C" : "";
            String codInfo = codAmt > 0
                    ? ("COLLECTED_QR".equals(resolvedCodMethod)
                            ? " • Khai báo COD QR chờ đối soát " + String.format("%,d", codAmt) + "đ"
                            : " • Đã thu tiền mặt COD " + String.format("%,d", codAmt) + "đ")
                    : "";
            item.setTrackingHistoryJson(appendTimelineStep(
                    item.getTrackingHistoryJson(),
                    "DELIVERED_POD",
                    "Giao thành công & lưu Ảnh POD • " + item.getRecipientPodName() + codInfo + tempInfo));
        }
        item.setUpdatedAt(now);
        ContainerCargoManifestItem saved = manifestItemRepository.save(item);

        if ("DELIVERED_POD".equals(nextStatus) && !wasAlreadyDelivered && hasText(saved.getAssignedShipperCode())) {
            final String finalCodMethod = resolvedCodMethod;
            shipperRepository.findByShipperCode(saved.getAssignedShipperCode()).ifPresent(shipper -> {
                if (codAmt > 0) {
                    if ("COLLECTED_QR".equals(finalCodMethod)) {
                        // QR is a declaration until an independent operator checks evidence.
                    } else {
                        long prevCash = shipper.getCodHoldingVnd() != null ? shipper.getCodHoldingVnd() : 0L;
                        shipper.setCodHoldingVnd(Math.addExact(prevCash, codAmt));
                    }
                }
                shipperRepository.save(shipper);
            });
            recomputeShipperShiftAfterStopCompletion(
                    saved.getHubCode(),
                    saved.getAssignedShipperCode(),
                    saved.getDeliveryLat(),
                    saved.getDeliveryLng(),
                    now);
        }
        emitRealtime(saved.getHubCode(), saved.getAssignedShipperCode(), "ITEM_DELIVERED_POD", saved.getItemCode());
        return saved;
    }

    /**
     * Nộp tiền mặt COD thu hộ cuối ca cho Thủ quỹ Bưu cục hoặc Chuyển khoản QR định danh về Công ty.
     * Đưa số dư tiền mặt cầm tay (cod_holding_vnd) về 0 ₫ để mở khóa Kết ca & nhận tuyến ngày tiếp
     * theo.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubShipperCodRemittance remitCodCash(RemitCodCashRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.shipper(request.getShipperCode());
        HubLocalShipper shipper = shipperRepository
                .findByShipperCode(request.getShipperCode().trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + request.getShipperCode()));
        hubIsolationValidator.validateShipperProfileEditAccess(authContext, shipper);

        hubIsolationValidator.validateShipperBelongsToHub(request.getHubCode(), shipper);
        if (codRemittanceRepository == null) throw new IllegalStateException("COD repository unavailable");
        var pending = codRemittanceRepository.findFirstByShipperCodeAndConfirmationStatusOrderByCreatedAtDesc(
                shipper.getShipperCode(), "PENDING_CONFIRMATION");
        if (pending.isPresent()) return pending.get();
        long holding = Objects.requireNonNullElse(shipper.getCodHoldingVnd(), 0L);
        var cashItems = manifestItemRepository
                .findByHubCodeAndAssignedShipperCodeOrderByItemCodeAsc(shipper.getHubCode(), shipper.getShipperCode())
                .stream()
                .filter(i -> shipper.getShipperCode().equals(i.getAssignedShipperCode()))
                .filter(i -> "COLLECTED_CASH".equals(i.getCodStatus()))
                .toList();
        long amount = cashItems.stream()
                .mapToLong(i -> Objects.requireNonNullElse(i.getCodAmountVnd(), 0L))
                .sum();
        if (holding <= 0 || amount != holding)
            throw new IllegalArgumentException("Số dư COD phải khớp tổng kiện tiền mặt chưa nộp");
        String channel = Objects.toString(request.getPaymentChannel(), "HUB_CASHIER")
                .trim()
                .toUpperCase(Locale.ROOT);
        if (!Set.of("HUB_CASHIER", "BANK_QR_TRANSFER").contains(channel))
            throw new IllegalArgumentException("Kênh nộp COD không hợp lệ");
        Instant now = Instant.now();
        var receipt = HubShipperCodRemittance.builder()
                .receiptCode("RCP-COD-" + UUID.randomUUID())
                .hubCode(shipper.getHubCode())
                .shipperCode(shipper.getShipperCode())
                .shipperName(shipper.getFullName())
                .remittedAmountVnd(amount)
                .paymentChannel(channel)
                .requestedBy(authContext.username())
                .confirmationStatus("PENDING_CONFIRMATION")
                .itemCodesCsv(cashItems.stream()
                        .map(ContainerCargoManifestItem::getItemCode)
                        .sorted()
                        .collect(Collectors.joining(",")))
                .note(request.getNote())
                .remittedAt(now)
                .createdAt(now)
                .build();
        var saved = codRemittanceRepository.save(receipt);
        emitRealtime(shipper.getHubCode(), shipper.getShipperCode(), "COD_REMIT_REQUESTED", saved.getReceiptCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubShipperCodRemittance confirmCodRemittance(
            String receiptCode, ConfirmCodRequest request, HubAuthContext actor) {
        var lockedShipper = codRemittanceRepository
                .findShipperCodeByReceiptCode(receiptCode)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy biên nhận"));
        if (workflowLock != null) workflowLock.shipper(lockedShipper);
        // First entity load follows the shipper lock, avoiding a stale wallet snapshot.
        var receipt = codRemittanceRepository.findByReceiptCode(receiptCode).orElseThrow();
        hubIsolationValidator.validateManagerRangeAuthority(actor, receipt.getHubCode());
        if (actor.username().equals(receipt.getRequestedBy()))
            throw new SecurityException("Người gửi không được tự xác nhận nộp COD");
        if (!hasText(request.evidenceReference())
                || request.evidenceReference().trim().length() < 10)
            throw new IllegalArgumentException("Cần mã chứng từ đối soát tối thiểu 10 ký tự");
        if ("CONFIRMED".equals(receipt.getConfirmationStatus())) {
            if (!request.evidenceReference().trim().equals(receipt.getConfirmationReference()))
                throw new IllegalArgumentException("Biên nhận đã chốt với chứng từ khác");
            return receipt;
        }
        if (!"PENDING_CONFIRMATION".equals(receipt.getConfirmationStatus()))
            throw new IllegalArgumentException("Biên nhận cũ chưa có quy trình xác nhận mới");
        var shipper =
                shipperRepository.findByShipperCode(receipt.getShipperCode()).orElseThrow();
        var codes = new HashSet<>(Arrays.asList(receipt.getItemCodesCsv().split(",")));
        var items = manifestItemRepository
                .findByHubCodeAndAssignedShipperCodeOrderByItemCodeAsc(receipt.getHubCode(), receipt.getShipperCode())
                .stream()
                .filter(i -> codes.contains(i.getItemCode()))
                .toList();
        long amount = items.stream()
                .mapToLong(i -> Objects.requireNonNullElse(i.getCodAmountVnd(), 0L))
                .sum();
        if (items.size() != codes.size()
                || items.stream()
                        .anyMatch(i -> !"COLLECTED_CASH".equals(i.getCodStatus())
                                || !shipper.getShipperCode().equals(i.getAssignedShipperCode()))
                || amount != receipt.getRemittedAmountVnd()
                || Objects.requireNonNullElse(shipper.getCodHoldingVnd(), 0L) < amount)
            throw new IllegalArgumentException("Kiện/số dư đã thay đổi; cần đối soát lại");
        Instant now = Instant.now();
        for (var item : items) {
            item.setCodStatus("REMITTED");
            item.setCodConfirmedBy(actor.username());
            item.setCodConfirmedAt(now);
            item.setCodConfirmationReference(request.evidenceReference().trim());
            item.setUpdatedAt(now);
        }
        manifestItemRepository.saveAll(items);
        shipper.setCodHoldingVnd(shipper.getCodHoldingVnd() - amount);
        shipper.setCodRemittedTodayVnd(
                Math.addExact(Objects.requireNonNullElse(shipper.getCodRemittedTodayVnd(), 0L), amount));
        shipper.setUpdatedAt(now);
        shipperRepository.save(shipper);
        receipt.setConfirmationStatus("CONFIRMED");
        receipt.setCashierConfirmedBy(actor.username());
        receipt.setConfirmedAt(now);
        receipt.setConfirmationReference(request.evidenceReference().trim());
        var saved = codRemittanceRepository.save(receipt);
        emitRealtime(receipt.getHubCode(), receipt.getShipperCode(), "COD_CASH_CONFIRMED", receiptCode);
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ContainerCargoManifestItem confirmQrCod(String itemCode, ConfirmCodRequest request, HubAuthContext actor) {
        if (workflowLock != null) workflowLock.items(List.of(itemCode));
        var item = manifestItemRepository
                .findByItemCode(itemCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy kiện"));
        hubIsolationValidator.validateManagerItemAccess(actor, item, "xác nhận COD QR");
        if (!hasText(request.evidenceReference())
                || request.evidenceReference().trim().length() < 10)
            throw new IllegalArgumentException("Cần chứng từ đối soát QR");
        var shipper = shipperRepository
                .findByShipperCode(item.getAssignedShipperCode())
                .orElseThrow();
        if (actor.username().equals(shipper.getAccountUsername()))
            throw new SecurityException("Không tự xác nhận QR của mình");
        if ("COLLECTED_QR".equals(item.getCodStatus())) {
            if (!request.evidenceReference().trim().equals(item.getCodConfirmationReference()))
                throw new IllegalArgumentException("QR đã chốt với chứng từ khác");
            return item;
        }
        if (!"DELIVERED_POD".equals(item.getDispatchStatus()) || !"QR_PENDING_CONFIRMATION".equals(item.getCodStatus()))
            throw new IllegalArgumentException("Kiện chưa có COD QR chờ xác nhận");
        item.setCodStatus("COLLECTED_QR");
        item.setCodConfirmedBy(actor.username());
        item.setCodConfirmedAt(Instant.now());
        item.setCodConfirmationReference(request.evidenceReference().trim());
        shipper.setCodCollectedQrTodayVnd(Math.addExact(
                Objects.requireNonNullElse(shipper.getCodCollectedQrTodayVnd(), 0L), item.getCodAmountVnd()));
        shipperRepository.save(shipper);
        var saved = manifestItemRepository.save(item);
        emitRealtime(item.getHubCode(), item.getAssignedShipperCode(), "COD_QR_CONFIRMED", itemCode);
        return saved;
    }

    /**
     * Kết ca làm việc tại Bưu cục (SPX 3-Gate End-of-Shift Checkout): 1) Không còn đơn
     * OUT_FOR_DELIVERY trên xe 2) Đã quét trả 100% đơn Giữ hàng (On-Hold) & Hàng Hoàn
     * (RETURN_PENDING) cho Thủ kho Bưu cục 3) Số dư tiền mặt COD cầm tay (cod_holding_vnd) = 0 ₫
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubLocalShipper endShiftCheckout(String shipperCode, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.shipper(shipperCode);
        HubLocalShipper shipper = shipperRepository
                .findByShipperCode(shipperCode.trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + shipperCode));
        hubIsolationValidator.validateShipperProfileEditAccess(authContext, shipper);

        List<ContainerCargoManifestItem> myItems = manifestItemRepository
                .findByHubCodeAndAssignedShipperCodeOrderByItemCodeAsc(shipper.getHubCode(), shipper.getShipperCode())
                .stream()
                .filter(i -> !Boolean.TRUE.equals(i.getIsDeleted()))
                .filter(i -> shipper.getShipperCode().equalsIgnoreCase(i.getAssignedShipperCode()))
                .toList();

        if (myItems.stream().anyMatch(i -> "QR_PENDING_CONFIRMATION".equals(i.getCodStatus())))
            throw new IllegalArgumentException("Còn COD QR chờ Điều hành xác nhận chứng từ");
        long inTransit = myItems.stream()
                .filter(i -> Set.of("OUT_FOR_DELIVERY", "ASSIGNED_TO_SHIPPER").contains(i.getDispatchStatus()))
                .count();
        if (inTransit > 0) {
            throw new IllegalArgumentException("Chưa thể Kết ca (Điều kiện 1/3): Còn "
                    + inTransit
                    + " kiện đang đi giao (OUT_FOR_DELIVERY) chưa đóng trạng thái!");
        }

        long unreturned = myItems.stream()
                .filter(i -> "NDR_RESCHEDULED".equalsIgnoreCase(i.getDispatchStatus())
                        || "RETURN_PENDING".equalsIgnoreCase(i.getDispatchStatus()))
                .count();
        if (unreturned > 0) {
            throw new IllegalArgumentException("Chưa thể Kết ca (Điều kiện 2/3): Còn "
                    + unreturned
                    + " kiện Hàng Giữ (On-Hold) / Hàng Hoàn chưa quét mã trả lại Thủ kho Bưu cục!");
        }

        long codHolding = shipper.getCodHoldingVnd() != null ? shipper.getCodHoldingVnd() : 0L;
        if (codHolding > 0L) {
            throw new IllegalArgumentException("Chưa thể Kết ca (Điều kiện 3/3): Còn "
                    + String.format("%,d", codHolding)
                    + " ₫ tiền mặt COD cầm tay chưa nộp cho Thủ quỹ / Chuyển khoản công ty!");
        }

        Instant now = Instant.now();
        shipper.setShiftStatus("OFF_SHIFT");
        shipper.setShiftEndedAt(now);
        shipper.setLastTelemetryAt(now);
        shipper.setUpdatedAt(now);
        HubLocalShipper saved = shipperRepository.save(shipper);

        boolean hasDelivered = myItems.stream()
                .anyMatch(i -> "DELIVERED_POD".equalsIgnoreCase(i.getDispatchStatus())
                        && i.getDeliveredAt() != null
                        && shipper.getShiftCheckedInAt() != null
                        && !i.getDeliveredAt().isBefore(shipper.getShiftCheckedInAt()));
        if (hasDelivered) {
            settleShiftPod(
                    SettleShiftPodRequest.builder()
                            .hubCode(shipper.getHubCode())
                            .shipperCode(shipper.getShipperCode())
                            .note("Chốt sổ tự động khi Kết ca chuẩn 3 điều kiện tại Bưu cục")
                            .build(),
                    authContext);
        }

        emitRealtime(saved.getHubCode(), saved.getShipperCode(), "HUB_SHIFT_ENDED", saved.getShipperCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubLocalShipper updateShipperTelemetryAndShift(
            String shipperCode, ShipperTelemetryUpdateRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.shipper(shipperCode);
        HubLocalShipper shipper = shipperRepository
                .findByShipperCode(shipperCode.trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + shipperCode));
        hubIsolationValidator.validateShipperProfileEditAccess(authContext, shipper);

        Instant now = Instant.now();
        if (hasText(request.getShiftStatus())) {
            String targetShift = request.getShiftStatus().trim().toUpperCase(Locale.ROOT);
            if (!targetShift.equals(shipper.getShiftStatus()))
                throw new IllegalArgumentException(
                        "Dùng điểm danh/kết ca hoặc thao tác kiện hàng để đổi trạng thái ca");
        }
        if (request.getCurrentLat() != null && request.getCurrentLng() != null) {
            shipper.setCurrentLat(request.getCurrentLat());
            shipper.setCurrentLng(request.getCurrentLng());
        }
        shipper.setLastTelemetryAt(now);
        shipper.setUpdatedAt(now);
        HubLocalShipper saved = shipperRepository.save(shipper);
        emitRealtime(saved.getHubCode(), saved.getShipperCode(), "SHIPPER_TELEMETRY_UPDATED", saved.getShipperCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubShipperShiftSettlement settleShiftPod(SettleShiftPodRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.shipper(request.getShipperCode());
        HubLocalShipper shipper = shipperRepository
                .findByShipperCode(request.getShipperCode().trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + request.getShipperCode()));
        hubIsolationValidator.validateShipperProfileEditAccess(authContext, shipper);

        List<ContainerCargoManifestItem> myItems = manifestItemRepository
                .findByHubCodeAndAssignedShipperCodeOrderByItemCodeAsc(shipper.getHubCode(), shipper.getShipperCode())
                .stream()
                .filter(i -> !Boolean.TRUE.equals(i.getIsDeleted()))
                .filter(i -> shipper.getShipperCode().equalsIgnoreCase(i.getAssignedShipperCode()))
                .toList();

        if (myItems.stream().anyMatch(i -> Set.of(
                                "OUT_FOR_DELIVERY", "NDR_RESCHEDULED", "RETURN_PENDING", "ASSIGNED_TO_SHIPPER")
                        .contains(i.getDispatchStatus()))
                || myItems.stream().anyMatch(i -> Set.of("COLLECTED_CASH", "QR_PENDING_CONFIRMATION")
                        .contains(Objects.toString(i.getCodStatus(), "")))
                || (shipper.getCodHoldingVnd() != null && shipper.getCodHoldingVnd() > 0))
            throw new IllegalArgumentException("Chưa thể quyết toán: còn hàng/chứng từ/COD chưa đối soát");
        if (shipper.getShiftCheckedInAt() == null) throw new IllegalArgumentException("Chưa có ca đang đối soát");
        List<ContainerCargoManifestItem> delivered = myItems.stream()
                .filter(i -> "DELIVERED_POD".equalsIgnoreCase(i.getDispatchStatus()))
                .filter(i -> i.getDeliveredAt() != null && !i.getDeliveredAt().isBefore(shipper.getShiftCheckedInAt()))
                .toList();

        if (delivered.isEmpty()) {
            throw new IllegalArgumentException("Chưa có kiện hàng nào hoàn tất POD trong ca để thực hiện đối soát.");
        }

        long baseFee = 0L;
        long coldBonus = 0L;
        long weightFee = 0L;
        for (ContainerCargoManifestItem item : delivered) {
            baseFee += BASE_STOP_FEE_VND;
            if (Boolean.TRUE.equals(item.getRequiresColdChain())) {
                coldBonus += COLD_CHAIN_BONUS_VND;
            }
            double w = item.getWeightKg() != null ? item.getWeightKg() : 50.0;
            weightFee += Math.round((w / 100.0) * WEIGHT_SURCHARGE_PER_100KG_VND);
        }

        var shiftItems = myItems.stream()
                .filter(i -> (i.getAssignedAt() != null && !i.getAssignedAt().isBefore(shipper.getShiftCheckedInAt()))
                        || (i.getDeliveredAt() != null && !i.getDeliveredAt().isBefore(shipper.getShiftCheckedInAt()))
                        || (i.getReturnedToHubAt() != null
                                && !i.getReturnedToHubAt().isBefore(shipper.getShiftCheckedInAt())))
                .toList();
        boolean questUnlocked = !shiftItems.isEmpty() && delivered.size() == shiftItems.size();
        long gemBonus = questUnlocked ? DAILY_GEM_BONUS_VND : 0L;
        long totalEarned = baseFee + coldBonus + weightFee + gemBonus;

        String shiftDate =
                shipper.getShiftCheckedInAt().atZone(VN_ZONE).toLocalDate().toString();
        Instant now = Instant.now();

        HubShipperShiftSettlement settlement = (shiftSettlementRepository != null
                        ? shiftSettlementRepository.findFirstByShipperCodeAndShiftDateOrderBySettledAtDesc(
                                shipper.getShipperCode(), shiftDate)
                        : Optional.<HubShipperShiftSettlement>empty())
                .orElseGet(() -> HubShipperShiftSettlement.builder()
                        .settlementCode("STL-"
                                + shipper.getShipperCode().replace("SHP-", "")
                                + "-"
                                + shiftDate.replace("-", ""))
                        .hubCode(shipper.getHubCode())
                        .shipperCode(shipper.getShipperCode())
                        .shipperName(shipper.getFullName())
                        .shiftDate(shiftDate)
                        .createdAt(now)
                        .build());

        settlement.setDeliveredPodCount(delivered.size());
        settlement.setTotalStopsCount(shiftItems.size());
        settlement.setBaseFeeVnd(baseFee);
        settlement.setWeightSurchargeVnd(weightFee);
        settlement.setColdChainBonusVnd(coldBonus);
        settlement.setSlaGemBonusVnd(gemBonus);
        settlement.setTotalEarnedVnd(totalEarned);
        settlement.setSettlementStatus("SETTLED");
        settlement.setSettledBy(authContext.username());
        settlement.setNote(
                hasText(request.getNote())
                        ? request.getNote().trim()
                        : "Đối soát tự động " + delivered.size() + "/" + myItems.size() + " chứng từ Photo POD hợp lệ");
        settlement.setSettledAt(now);

        HubShipperShiftSettlement saved =
                shiftSettlementRepository != null ? shiftSettlementRepository.save(settlement) : settlement;
        emitRealtime(shipper.getHubCode(), shipper.getShipperCode(), "SHIFT_POD_SETTLED", saved.getSettlementCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ContainerCargoManifestItem softDeleteManifestItem(String itemCode, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.items(List.of(itemCode));
        ContainerCargoManifestItem item = manifestItemRepository
                .findByItemCode(itemCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy kiện hàng: " + itemCode));
        hubIsolationValidator.validateManagerItemAccess(authContext, item, "xóa mềm");
        if (!Set.of("AT_HUB", "SYNCED_TO_HUB").contains(Objects.toString(item.getDispatchStatus(), "")))
            throw new IllegalArgumentException("Chỉ xóa kiện chưa phân công; phải giữ chứng từ vận hành/COD");
        Instant now = Instant.now();
        item.setIsDeleted(true);
        item.setDeletedAt(now);
        item.setDeletedBy(authContext.username());
        item.setUpdatedAt(now);
        ContainerCargoManifestItem saved = manifestItemRepository.save(item);
        emitRealtime(saved.getHubCode(), saved.getAssignedShipperCode(), "ITEM_SOFT_DELETED", saved.getItemCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ContainerCargoManifestItem restoreManifestItem(String itemCode, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.items(List.of(itemCode));
        hubIsolationValidator.requireAuthenticatedContext(authContext);
        ContainerCargoManifestItem item = manifestItemRepository
                .findByItemCode(itemCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy kiện hàng: " + itemCode));
        hubIsolationValidator.validateManagerItemAccess(authContext, item, "khôi phục");
        item.setIsDeleted(false);
        item.setDeletedAt(null);
        item.setDeletedBy(null);
        item.setUpdatedAt(Instant.now());
        ContainerCargoManifestItem saved = manifestItemRepository.save(item);
        emitRealtime(saved.getHubCode(), saved.getAssignedShipperCode(), "ITEM_RESTORED", saved.getItemCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubLocalShipper updateShipperProfile(
            String shipperCode, UpdateShipperProfileRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.shipper(shipperCode);
        HubLocalShipper shipper = shipperRepository
                .findByShipperCode(shipperCode.trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + shipperCode));
        hubIsolationValidator.validateShipperProfileEditAccess(authContext, shipper);

        if (hasText(request.getFullName()))
            shipper.setFullName(request.getFullName().trim());
        if (request.getAvatarUrl() != null)
            shipper.setAvatarUrl(
                    request.getAvatarUrl().isBlank()
                            ? null
                            : request.getAvatarUrl().trim());
        if (hasText(request.getPhone())) shipper.setPhone(request.getPhone().trim());
        if (hasText(request.getPermanentAddress()))
            shipper.setPermanentAddress(request.getPermanentAddress().trim());
        if (hasText(request.getEmergencyContactName()))
            shipper.setEmergencyContactName(request.getEmergencyContactName().trim());
        if (hasText(request.getEmergencyContactPhone()))
            shipper.setEmergencyContactPhone(request.getEmergencyContactPhone().trim());
        if (hasText(request.getCccdMasked()))
            shipper.setCccdMasked(request.getCccdMasked().trim());
        if (hasText(request.getCccdIssuedBy()))
            shipper.setCccdIssuedBy(request.getCccdIssuedBy().trim());
        if (hasText(request.getCccdIssuedDate()))
            shipper.setCccdIssuedDate(request.getCccdIssuedDate().trim());
        if (hasText(request.getCriminalRecordCode()))
            shipper.setCriminalRecordCode(request.getCriminalRecordCode().trim());
        if (hasText(request.getDriverLicenseClass()))
            shipper.setDriverLicenseClass(request.getDriverLicenseClass().trim().toUpperCase(Locale.ROOT));
        if (hasText(request.getDriverLicenseMasked()))
            shipper.setDriverLicenseMasked(request.getDriverLicenseMasked().trim());
        if (hasText(request.getDriverLicenseExpiryDate()))
            shipper.setDriverLicenseExpiryDate(
                    request.getDriverLicenseExpiryDate().trim());
        if (request.getColdChainCertified() != null) shipper.setColdChainCertified(request.getColdChainCertified());
        if (hasText(request.getVehiclePlate()))
            shipper.setVehiclePlate(request.getVehiclePlate().trim().toUpperCase(Locale.ROOT));
        if (hasText(request.getVehicleType()))
            shipper.setVehicleType(request.getVehicleType().trim());
        if (hasText(request.getVehicleRegistrationNo()))
            shipper.setVehicleRegistrationNo(request.getVehicleRegistrationNo().trim());
        if (hasText(request.getGpsDeviceCode()))
            shipper.setGpsDeviceCode(request.getGpsDeviceCode().trim().toUpperCase(Locale.ROOT));
        if (hasText(request.getInspectionExpiryDate()))
            shipper.setInspectionExpiryDate(request.getInspectionExpiryDate().trim());
        if (hasText(request.getInsuranceExpiryDate()))
            shipper.setInsuranceExpiryDate(request.getInsuranceExpiryDate().trim());
        if (hasText(request.getHealthCheckExpiryDate()))
            shipper.setHealthCheckExpiryDate(request.getHealthCheckExpiryDate().trim());
        if (hasText(request.getShiftStatus())
                && !request.getShiftStatus().trim().equalsIgnoreCase(shipper.getShiftStatus()))
            throw new IllegalArgumentException("Hồ sơ không được thay đổi trạng thái ca; dùng điểm danh/kết ca");
        shipper.setUpdatedAt(Instant.now());
        HubLocalShipper saved = shipperRepository.save(shipper);
        emitRealtime(saved.getHubCode(), saved.getShipperCode(), "SHIPPER_PROFILE_UPDATED", saved.getShipperCode());
        return saved;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HubLocalShipper verifyShipperKyc(
            String shipperCode, VerifyShipperKycRequest request, HubAuthContext authContext) {
        if (workflowLock != null) workflowLock.shipper(shipperCode);
        HubLocalShipper shipper = shipperRepository
                .findByShipperCode(shipperCode.trim())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper: " + shipperCode));
        hubIsolationValidator.validateShipperVerificationAccess(authContext, shipper);

        Instant now = Instant.now();
        String nextStatus = request.getKycStatus().trim().toUpperCase(Locale.ROOT);
        shipper.setKycStatus(nextStatus);
        shipper.setKycNote(hasText(request.getKycNote()) ? request.getKycNote().trim() : null);
        if ("VERIFIED".equals(nextStatus)) {
            shipper.setKycVerifiedAt(now);
            shipper.setKycVerifiedBy(authContext.username());
        } else {
            shipper.setKycVerifiedAt(null);
            shipper.setKycVerifiedBy(authContext.username());
        }
        shipper.setUpdatedAt(now);
        HubLocalShipper saved = shipperRepository.save(shipper);
        emitRealtime(saved.getHubCode(), saved.getShipperCode(), "SHIPPER_KYC_VERIFIED", saved.getShipperCode());
        return saved;
    }

    private long countShipperItemsByStatus(String hubCode, String shipperCode, Set<String> statuses) {
        List<ContainerCargoManifestItem> items = manifestItemRepository.findByHubCodeOrderByItemCodeAsc(hubCode);
        if (items == null) return 0L;
        return items.stream()
                .filter(i -> !Boolean.TRUE.equals(i.getIsDeleted()))
                .filter(i -> shipperCode.equalsIgnoreCase(i.getAssignedShipperCode()))
                .filter(i -> i.getDispatchStatus() != null
                        && statuses.contains(i.getDispatchStatus().toUpperCase(Locale.ROOT)))
                .count();
    }

    private void syncShipperShiftAndGpsAfterMutation(
            String shipperCode, Double lat, Double lng, boolean forceOnDelivery, Instant now) {
        if (!hasText(shipperCode)) return;
        shipperRepository.findByShipperCode(shipperCode).ifPresent(shipper -> {
            if (forceOnDelivery) {
                shipper.setShiftStatus("ON_DELIVERY");
                shipper.setShiftEndedAt(null);
                if (shipper.getShiftCheckedInAt() == null) {
                    shipper.setShiftCheckedInAt(now);
                }
            }
            if (lat != null && lng != null) {
                shipper.setCurrentLat(lat);
                shipper.setCurrentLng(lng);
            }
            shipper.setLastTelemetryAt(now);
            shipper.setUpdatedAt(now);
            shipperRepository.save(shipper);
        });
    }

    private void recomputeShipperShiftAfterStopCompletion(
            String hubCode, String shipperCode, Double completedLat, Double completedLng, Instant now) {
        long remainingInTransit = countShipperItemsByStatus(hubCode, shipperCode, Set.of("OUT_FOR_DELIVERY"));

        shipperRepository.findByShipperCode(shipperCode).ifPresent(shipper -> {
            if (completedLat != null && completedLng != null) {
                shipper.setCurrentLat(completedLat);
                shipper.setCurrentLng(completedLng);
                shipper.setCompletedOrdersMonth(
                        (shipper.getCompletedOrdersMonth() != null ? shipper.getCompletedOrdersMonth() : 0) + 1);
            }
            shipper.setShiftStatus(remainingInTransit > 0 ? "ON_DELIVERY" : "AVAILABLE");
            shipper.setLastTelemetryAt(now);
            shipper.setUpdatedAt(now);
            shipperRepository.save(shipper);
        });
    }

    private String appendTimelineStep(String existingJson, String status, String note) {
        List<Map<String, Object>> steps = new ArrayList<>();
        if (hasText(existingJson)) {
            try {
                List<Map<String, Object>> parsed =
                        objectMapper.readValue(existingJson, new TypeReference<List<Map<String, Object>>>() {});
                if (parsed != null) {
                    steps.addAll(parsed);
                }
            } catch (Exception ignored) {
                // ignore malformed legacy string
            }
        }
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("time", ZonedDateTime.now(VN_ZONE).format(HH_MM_FMT));
        entry.put("status", status);
        entry.put("note", note);
        steps.add(entry);
        try {
            return objectMapper.writeValueAsString(steps);
        } catch (Exception ex) {
            return existingJson;
        }
    }

    private void emitRealtime(String hubCode, String shipperCode, String eventType, String refCode) {
        if (realtimeBroadcaster == null) return;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    realtimeBroadcaster.broadcastMutation(hubCode, shipperCode, eventType, refCode);
                }
            });
        } else realtimeBroadcaster.broadcastMutation(hubCode, shipperCode, eventType, refCode);
    }

    private void requireActiveShift(String code) {
        var shipper = shipperRepository
                .findByShipperCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Chưa gán shipper"));
        if (shipper.getShiftCheckedInAt() == null || shipper.getShiftEndedAt() != null)
            throw new IllegalArgumentException("Shipper phải điểm danh ca trước khi nhận tải");
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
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
}
