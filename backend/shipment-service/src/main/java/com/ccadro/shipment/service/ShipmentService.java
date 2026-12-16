package com.ccadro.shipment.service;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.shipment.dto.request.DispatchOrderRequest;
import com.ccadro.shipment.dto.request.ShipmentCreationRequest;
import com.ccadro.shipment.dto.response.DispatchOrderResponse;
import com.ccadro.shipment.dto.response.ShipmentResponse;
import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.exception.ErrorCode;
import com.ccadro.shipment.exception.ResourceNotFoundException;
import com.ccadro.shipment.mapper.ShipmentMapper;
import com.ccadro.shipment.repository.ShipmentRepository;
import com.ccadro.shipment.util.DistanceUtils;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

/**
 * Quản lý đơn hàng vận tải (Shipment Domain Service - UC04): - Tạo đơn hàng với tọa độ GPS MySQL
 * Spatial (Point 4326). - Chuẩn hóa cự ly Haversine (DistanceUtils). - Cô lập dữ liệu theo khách
 * hàng (BRULE-16).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ShipmentService {

    ShipmentRepository shipmentRepository;
    ShipmentMapper shipmentMapper;
    DispatchOrderService dispatchOrderService;

    public List<ShipmentResponse> getAllShipmentResponses() {
        return getAllShipmentResponses(null, false);
    }

    public List<ShipmentResponse> getAllShipmentResponses(String q, boolean includeDeleted) {
        return getAllShipmentResponses(q, includeDeleted, null, null);
    }

    public List<ShipmentResponse> getAllShipmentResponses(
            String q, boolean includeDeleted, Integer page, Integer size) {
        Pageable pageable = createPageable(page, size);
        return shipmentMapper.toResponseList(
                shipmentRepository.search(q, includeDeleted, pageable).getContent());
    }

    public ShipmentResponse getShipmentResponseById(UUID id) {
        Shipment shipment = findShipmentOrThrow(id);
        return shipmentMapper.toResponse(shipment);
    }

    @Transactional
    public ShipmentResponse createShipmentResponse(ShipmentCreationRequest request) {
        if (shipmentRepository.findByShipmentCode(request.getShipmentCode()).isPresent()) {
            throw new AppException(ErrorCode.SHIPMENT_CODE_EXISTS);
        }
        if (request.getPickupTimePlanned() != null
                && request.getDeliveryDeadline() != null
                && request.getDeliveryDeadline().isBefore(request.getPickupTimePlanned()))
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Hạn giao phải sau thời gian lấy hàng");
        Shipment shipment = shipmentMapper.toEntity(request);
        DistanceUtils.normalizeDistance(shipment, request);
        return shipmentMapper.toResponse(shipmentRepository.saveAndFlush(shipment));
    }

    /** Ủy quyền lệnh điều vận xuất bến sang DispatchOrderService (TASK-17 / UC06) */
    @Transactional
    public DispatchOrderResponse createDispatchOrder(DispatchOrderRequest request) {
        return dispatchOrderService.createDispatchOrder(request);
    }

    public DispatchOrderResponse getDispatchOrderByShipmentId(UUID shipmentId) {
        return dispatchOrderService.getDispatchOrderByShipmentId(shipmentId);
    }

    private Shipment findShipmentOrThrow(UUID id) {
        return shipmentRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.SHIPMENT_NOT_FOUND));
    }

    // --- Legacy methods for backward compatibility ---
    public List<Shipment> getAllShipments() {
        return shipmentRepository.findAll();
    }

    public Shipment getShipmentById(UUID id) {
        return shipmentRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with ID: " + id));
    }

    public Shipment getShipmentByCode(String code) {
        return shipmentRepository
                .findByShipmentCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with code: " + code));
    }

    public List<ShipmentResponse> getShipmentsByCustomerId(String customerId) {
        return getShipmentsByCustomerId(customerId, null, false);
    }

    public List<ShipmentResponse> getShipmentsByCustomerId(String customerId, String q, boolean includeDeleted) {
        return getShipmentsByCustomerId(customerId, q, includeDeleted, null, null);
    }

    public List<ShipmentResponse> getShipmentsByCustomerId(
            String customerId, String q, boolean includeDeleted, Integer page, Integer size) {
        Pageable pageable = createPageable(page, size);
        return shipmentRepository.searchByCustomer(customerId, q, includeDeleted, pageable).getContent().stream()
                .map(shipmentMapper::toResponse)
                .toList();
    }

    private Pageable createPageable(Integer page, Integer size) {
        if (page == null && size == null) {
            return Pageable.unpaged();
        }
        int requestedPage = page == null ? 0 : Math.max(page, 0);
        int requestedSize = size == null ? 50 : Math.min(Math.max(size, 1), 200);
        return PageRequest.of(requestedPage, requestedSize);
    }

    @Transactional
    public ShipmentResponse softDeleteShipment(UUID id, String deletedBy) {
        Shipment shipment = shipmentRepository
                .findForDispatch(id)
                .orElseThrow(() -> new AppException(ErrorCode.SHIPMENT_NOT_FOUND));
        if (!java.util.Set.of("DRAFT", "PENDING", "PLANNED", "CANCELLED", "COMPLETED")
                        .contains(shipment.getStatus())
                || shipmentRepository.countOpenOperations(id) > 0)
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Không xóa vận đơn đã phân công hoặc đang vận chuyển");
        if (!"COMPLETED".equals(shipment.getStatus())
                && shipmentRepository.countUnresolvedPayments(shipment.getShipmentCode()) > 0)
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Cần đối soát hoặc hủy/hoàn hóa đơn trước khi đóng vận đơn chưa hoàn thành");
        java.time.Instant now = java.time.Instant.now();
        shipment.setIsDeleted(true);
        shipment.setDeletedAt(now);
        shipment.setDeletedBy(deletedBy != null && !deletedBy.isBlank() ? deletedBy : "DISPATCHER");
        shipment.setUpdatedAt(now);
        return shipmentMapper.toResponse(shipmentRepository.save(shipment));
    }

    @Transactional
    public ShipmentResponse restoreShipment(UUID id) {
        Shipment shipment = findShipmentOrThrow(id);
        shipment.setIsDeleted(false);
        shipment.setDeletedAt(null);
        shipment.setDeletedBy(null);
        shipment.setUpdatedAt(java.time.Instant.now());
        return shipmentMapper.toResponse(shipmentRepository.save(shipment));
    }
}
