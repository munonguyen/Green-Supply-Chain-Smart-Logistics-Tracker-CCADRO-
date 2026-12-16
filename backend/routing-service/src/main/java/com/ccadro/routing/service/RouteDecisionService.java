package com.ccadro.routing.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.routing.dto.request.RerouteVersionRequest;
import com.ccadro.routing.dto.request.RouteDecisionRequest;
import com.ccadro.routing.dto.response.RouteDecisionResponse;
import com.ccadro.routing.entity.RouteCandidate;
import com.ccadro.routing.entity.RouteDecision;
import com.ccadro.routing.entity.RouteVersion;
import com.ccadro.routing.exception.AppException;
import com.ccadro.routing.exception.ErrorCode;
import com.ccadro.routing.mapper.RouteDecisionMapper;
import com.ccadro.routing.repository.RouteCandidateRepository;
import com.ccadro.routing.repository.RouteDecisionRepository;
import com.ccadro.routing.repository.RouteVersionRepository;
import com.ccadro.routing.validate.RouteDecisionValidator;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

/**
 * Service quản lý phê duyệt lộ trình và phiên bản tuyến đường (TASK-06 / UC05 & BRULE-09): -
 * Dispatcher Human-in-the-Loop: Phê duyệt phương án tuyến chính thức. - Lưu vết quyết định (Audit
 * Trail) trong RouteDecision. - Quản lý bất biến lịch sử các phiên bản lộ trình (RouteVersion v1,
 * v2...).
 */
@Service
@Transactional(readOnly = true)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class RouteDecisionService {

    RouteCandidateRepository routeCandidateRepository;
    RouteDecisionRepository routeDecisionRepository;
    RouteVersionRepository routeVersionRepository;
    RouteDecisionMapper routeDecisionMapper;
    RouteDecisionValidator routeDecisionValidator;
    RouteSelectionLock selectionLock;

    public RouteDecisionService(
            RouteCandidateRepository routeCandidateRepository,
            RouteDecisionRepository routeDecisionRepository,
            RouteVersionRepository routeVersionRepository,
            RouteDecisionMapper routeDecisionMapper) {
        this(
                routeCandidateRepository,
                routeDecisionRepository,
                routeVersionRepository,
                routeDecisionMapper,
                new RouteDecisionValidator(routeCandidateRepository));
    }

    public RouteDecisionService(
            RouteCandidateRepository routeCandidateRepository,
            RouteDecisionRepository routeDecisionRepository,
            RouteVersionRepository routeVersionRepository,
            RouteDecisionMapper routeDecisionMapper,
            RouteDecisionValidator routeDecisionValidator) {
        this(
                routeCandidateRepository,
                routeDecisionRepository,
                routeVersionRepository,
                routeDecisionMapper,
                routeDecisionValidator,
                null);
    }

    @Autowired
    public RouteDecisionService(
            RouteCandidateRepository routeCandidateRepository,
            RouteDecisionRepository routeDecisionRepository,
            RouteVersionRepository routeVersionRepository,
            RouteDecisionMapper routeDecisionMapper,
            RouteDecisionValidator routeDecisionValidator,
            RouteSelectionLock selectionLock) {
        this.selectionLock = selectionLock;
        this.routeCandidateRepository = routeCandidateRepository;
        this.routeDecisionRepository = routeDecisionRepository;
        this.routeVersionRepository = routeVersionRepository;
        this.routeDecisionMapper = routeDecisionMapper;
        this.routeDecisionValidator = routeDecisionValidator;
    }

    /**
     * Điều phối viên chốt phương án tuyến chính thức và khởi tạo RouteVersion mới ở trạng thái
     * ACTIVE.
     */
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public RouteDecisionResponse selectRoute(RouteDecisionRequest request) {
        RouteCandidate selectedCandidate = routeDecisionValidator.requireSelectedCandidate(
                request.getSelectedCandidateId(), request.getShipmentId());

        if (selectionLock != null) selectionLock.lock(request.getShipmentId(), true);
        // Cập nhật cờ isSelected cho tập ứng viên của đơn hàng
        List<RouteCandidate> allCandidates = routeCandidateRepository.findByShipmentId(request.getShipmentId());
        for (RouteCandidate candidate : allCandidates) {
            candidate.setSelected(candidate.getId().equals(selectedCandidate.getId()));
        }
        routeCandidateRepository.saveAll(allCandidates);

        // Lưu vết quyết định của Điều phối viên (Audit Trail)
        RouteDecision decision = routeDecisionMapper.toEntity(request);
        routeDecisionValidator.applyDefaultAuditMetadata(decision);
        decision.setDecidedAt(Instant.now());
        RouteDecision savedDecision = routeDecisionRepository.save(decision);

        // Vô hiệu hóa các RouteVersion cũ và tạo RouteVersion mới (v1, v2...)
        List<RouteVersion> existingVersions =
                routeVersionRepository.findByShipmentIdOrderByVersionNumberDesc(request.getShipmentId());
        int nextVersionNumber =
                existingVersions.isEmpty() ? 1 : existingVersions.get(0).getVersionNumber() + 1;
        for (RouteVersion oldVersion : existingVersions) {
            oldVersion.setActive(false);
        }
        routeVersionRepository.saveAll(existingVersions);

        RouteVersion newVersion = new RouteVersion();
        newVersion.setShipmentId(request.getShipmentId());
        newVersion.setVersionNumber(nextVersionNumber);
        newVersion.setRouteGeometry(selectedCandidate.getRouteGeometry());
        newVersion.setTotalDistanceMeters(selectedCandidate.getDistanceMeters());
        newVersion.setTotalDurationSeconds(selectedCandidate.getDurationSeconds());
        newVersion.setActive(true);
        newVersion.setReason(nextVersionNumber == 1 ? "INITIAL_PLANNING" : "DISPATCHER_RESELECTION");
        newVersion.setRoutingMetadataJson(selectedCandidate.getMetricsBreakdownJson());
        newVersion.setCreatedAt(Instant.now());
        routeVersionRepository.save(newVersion);

        return routeDecisionMapper.toResponse(savedDecision);
    }

    public RouteVersion getActiveRouteVersion(UUID shipmentId) {
        return routeVersionRepository
                .findByShipmentIdAndIsActiveTrue(shipmentId)
                .orElseThrow(() -> new AppException(
                        ErrorCode.ROUTE_NOT_FOUND, "Chưa có phiên bản lộ trình hiệu lực cho đơn hàng: " + shipmentId));
    }

    public List<RouteVersion> getRouteVersions(UUID shipmentId) {
        return routeVersionRepository.findByShipmentIdOrderByVersionNumberDesc(shipmentId);
    }

    /**
     * UC10 / BRULE-09: Kích hoạt RouteVersion mới khi Dispatcher phê duyệt đổi tuyến động (ACCEPTED).
     */
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public RouteVersion createDynamicRerouteVersion(RerouteVersionRequest request) {
        if (request.getSelectedCandidateId() == null || request.getProposalId() == null) {
            throw new AppException(
                    ErrorCode.ROUTING_PROVIDER_FAILED,
                    "Đổi tuyến cần phương án đường đã lưu từ nhà cung cấp và mã đề xuất phê duyệt");
        }
        if (selectionLock != null) selectionLock.lock(request.getShipmentId(), false);
        String reason = "REROUTE_PROPOSAL_" + request.getProposalId();
        var priorActivation = routeVersionRepository.findByShipmentIdAndReason(request.getShipmentId(), reason);
        if (priorActivation.isPresent()) {
            if (!priorActivation.get().isActive())
                throw new AppException(
                        ErrorCode.INVALID_REQUEST_ARGUMENT,
                        "Đề xuất này đã được thay thế bằng phiên bản tuyến mới hơn");
            return priorActivation.get();
        }
        RouteCandidate source =
                routeDecisionValidator.requireRoadCandidate(request.getSelectedCandidateId(), request.getShipmentId());
        if (source.getCreatedAt() == null
                || source.getCreatedAt().isBefore(Instant.now().minusSeconds(600)))
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT, "Phương án đổi tuyến đã cũ; cần tính lại từ GPS hiện tại");
        List<RouteVersion> existingVersions =
                routeVersionRepository.findByShipmentIdOrderByVersionNumberDesc(request.getShipmentId());
        int nextVersionNumber =
                existingVersions.isEmpty() ? 1 : existingVersions.get(0).getVersionNumber() + 1;
        for (RouteVersion oldVersion : existingVersions) {
            oldVersion.setActive(false);
        }
        routeVersionRepository.saveAll(existingVersions);

        RouteVersion newVersion = new RouteVersion();
        newVersion.setShipmentId(request.getShipmentId());
        newVersion.setVersionNumber(nextVersionNumber);
        newVersion.setRouteGeometry(source.getRouteGeometry());
        newVersion.setTotalDistanceMeters(source.getDistanceMeters());
        newVersion.setTotalDurationSeconds(source.getDurationSeconds());
        newVersion.setActive(true);
        newVersion.setReason(reason);
        newVersion.setRoutingMetadataJson(source.getMetricsBreakdownJson());
        newVersion.setCreatedAt(Instant.now());
        return routeVersionRepository.save(newVersion);
    }
}
