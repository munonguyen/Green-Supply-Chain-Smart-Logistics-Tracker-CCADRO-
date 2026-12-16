package com.ccadro.shipment.saga;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import com.ccadro.shipment.dto.request.DispatchOrderRequest;
import com.ccadro.shipment.dto.response.DispatchOrderResponse;
import com.ccadro.shipment.entity.DispatchOrder;
import com.ccadro.shipment.entity.OutboxEvent;
import com.ccadro.shipment.entity.SagaStateLog;
import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.exception.ErrorCode;
import com.ccadro.shipment.mapper.DispatchOrderMapper;
import com.ccadro.shipment.repository.DispatchOrderRepository;
import com.ccadro.shipment.repository.OutboxEventRepository;
import com.ccadro.shipment.repository.SagaStateLogRepository;
import com.ccadro.shipment.repository.ShipmentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

/**
 * Trip Dispatch Orchestration Saga (UC06): Quản lý giao dịch phân tán giữa 4 Microservices
 * (Shipment, Asset, Routing, Tracking) Giữ chỗ xe và tài xế cùng giao dịch MySQL với lệnh điều
 * phối.
 */
@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TripDispatchSagaOrchestrator {

    final com.ccadro.security.InternalRestClientFactory internalClients;
    final ShipmentRepository shipmentRepository;
    final DispatchOrderRepository dispatchOrderRepository;
    final SagaStateLogRepository sagaStateLogRepository;
    final OutboxEventRepository outboxEventRepository;
    final DispatchReservation dispatchReservation;
    final DispatchOrderMapper dispatchOrderMapper;
    final ObjectMapper objectMapper;
    final org.springframework.transaction.PlatformTransactionManager transactionManager;

    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Value("${services.routing.url:http://localhost:8083}")
    String routingServiceUrl = "http://localhost:8083";

    @Value("${services.tracking.url:http://localhost:8084}")
    String trackingServiceUrl = "http://localhost:8084";

    @Value("${ccadro.dispatch.strict-remote-validation:true}")
    boolean strictRemoteValidation = true;

    /**
     * Never hold database locks while another service creates rows with shared-schema foreign keys.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public DispatchOrderResponse executeDispatchSaga(DispatchOrderRequest request) {
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        DispatchWork work = tx.execute(status -> reserveDispatch(request));
        try {
            UUID route = verifyActiveRoute(request.getShipmentId(), request.getVehicleId());
            if (route == null) throw new AppException(ErrorCode.ROUTE_NOT_FOUND);
            if (request.getAssignedRouteVersionId() != null
                            && !request.getAssignedRouteVersionId().equals(route)
                    || work.order().getAssignedRouteVersionId() != null
                            && !work.order().getAssignedRouteVersionId().equals(route))
                throw new AppException(
                        ErrorCode.INVALID_REQUEST_ARGUMENT, "Active route changed; reconcile the pending assignment");
            final UUID verifiedRoute = route;
            tx.executeWithoutResult(status -> {
                shipmentRepository.findForDispatch(request.getShipmentId()).orElseThrow();
                var saga = sagaStateLogRepository.findById(work.saga().getId()).orElseThrow();
                requireClaim(saga, work.claim());
                var order = dispatchOrderRepository
                        .findByDispatchCode(request.getDispatchCode())
                        .orElseThrow();
                order.setAssignedRouteVersionId(verifiedRoute);
                dispatchOrderRepository.save(order);
                saga.setCurrentStep("STEP_3_CREATE_TRIP");
                saga.setClaimExpiresAt(Instant.now().plusSeconds(120));
                sagaStateLogRepository.save(saga);
            });
            UUID trip = registerTripWithTrackingService(
                    request.getShipmentId(),
                    request.getVehicleId(),
                    request.getDriverId(),
                    route,
                    work.shipment().getCustomerId());
            if (trip == null) throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT);
            return tx.execute(status -> completeDispatch(request, work, trip, verifiedRoute));
        } catch (RuntimeException failure) {
            // A timeout cannot prove that Tracking rolled back. Keep assets reserved and the same
            // dispatch code resumable; never free them or create another trip automatically.
            tx.executeWithoutResult(status -> {
                shipmentRepository.findForDispatch(request.getShipmentId()).orElseThrow();
                var saga = sagaStateLogRepository.findById(work.saga().getId()).orElseThrow();
                if (!java.util.Objects.equals(work.claim(), saga.getClaimToken())
                        || !"STARTED".equals(saga.getSagaStatus())) return;
                saga.setClaimExpiresAt(null);
                saga.setSagaStatus("RECOVERY_REQUIRED");
                saga.setFailureReason(
                        "Remote dispatch step unresolved; resume the same dispatch code after" + " reconciliation");
                saga.setUpdatedAt(Instant.now());
                sagaStateLogRepository.save(saga);
            });
            throw failure;
        }
    }

    private record DispatchWork(Shipment shipment, DispatchOrder order, SagaStateLog saga, UUID claim) {}

    private void beginClaim(SagaStateLog saga) {
        saga.setClaimToken(UUID.randomUUID());
        saga.setClaimExpiresAt(Instant.now().plusSeconds(120));
        saga.setUpdatedAt(Instant.now());
        saga.setSagaStatus("STARTED");
    }

    static void requireClaim(SagaStateLog saga, UUID token) {
        if (!java.util.Objects.equals(token, saga.getClaimToken())
                || !"STARTED".equals(saga.getSagaStatus())
                || saga.getClaimExpiresAt() == null
                || !saga.getClaimExpiresAt().isAfter(Instant.now()))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Lượt điều phối đã hết hiệu lực hoặc được phục hồi");
    }

    private DispatchWork reserveDispatch(DispatchOrderRequest request) {
        Shipment shipment = shipmentRepository
                .findForDispatch(request.getShipmentId())
                .orElseThrow(() -> new AppException(ErrorCode.SHIPMENT_NOT_FOUND));
        if (Boolean.TRUE.equals(shipment.getIsDeleted())) throw new AppException(ErrorCode.SHIPMENT_NOT_FOUND);
        var previous = dispatchOrderRepository.findByDispatchCode(request.getDispatchCode());
        if (previous.isPresent() && "PROCESSING".equals(previous.get().getStatus())) {
            var order = previous.get();
            if (!shipment.getId().equals(order.getShipmentId())
                    || !request.getVehicleId().equals(order.getVehicleId())
                    || !request.getDriverId().equals(order.getDriverId())
                    || request.getContainerId() != null
                            && !request.getContainerId().equals(order.getContainerId()))
                throw new AppException(
                        ErrorCode.INVALID_REQUEST_ARGUMENT, "Retry must retain the original dispatch assignment");
            var saga = sagaStateLogRepository
                    .findFirstByShipmentIdOrderByCreatedAtDesc(shipment.getId())
                    .orElseThrow();
            if (!"RECOVERY_REQUIRED".equals(saga.getSagaStatus()))
                throw new AppException(ErrorCode.SHIPMENT_ALREADY_DISPATCHED);
            beginClaim(saga);
            sagaStateLogRepository.save(saga);
            return new DispatchWork(shipment, order, saga, saga.getClaimToken());
        }
        if ("DISPATCHED".equalsIgnoreCase(shipment.getStatus())
                || dispatchOrderRepository.existsByShipmentIdAndStatusNotIn(
                        shipment.getId(), java.util.List.of("FAILED", "CANCELLED")))
            throw new AppException(ErrorCode.SHIPMENT_ALREADY_DISPATCHED);
        if (dispatchOrderRepository.existsByDispatchCode(request.getDispatchCode()))
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Dispatch code already exists");
        UUID container = dispatchReservation.reserve(shipment, request.getVehicleId(), request.getDriverId());
        if (request.getContainerId() != null && !request.getContainerId().equals(container))
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Container does not match shipment assignment");
        DispatchOrder order = dispatchOrderMapper.toEntity(request);
        order.setContainerId(container);
        // Trust only the active route obtained from Routing, not the caller's requested UUID.
        order.setAssignedRouteVersionId(null);
        order.setStatus("PROCESSING");
        order.setDispatchedAt(Instant.now());
        dispatchOrderRepository.save(order);
        var saga = SagaStateLog.builder()
                .sagaType("TRIP_DISPATCH_SAGA_UC06")
                .shipmentId(shipment.getId())
                .vehicleId(request.getVehicleId())
                .driverId(request.getDriverId())
                .currentStep("STEP_2_LOCK_ROUTE")
                .sagaStatus("STARTED")
                .build();
        beginClaim(saga);
        sagaStateLogRepository.save(saga);
        return new DispatchWork(shipment, order, saga, saga.getClaimToken());
    }

    private DispatchOrderResponse completeDispatch(
            DispatchOrderRequest request, DispatchWork work, UUID trip, UUID route) {
        Shipment shipment =
                shipmentRepository.findForDispatch(request.getShipmentId()).orElseThrow();
        DispatchOrder order = dispatchOrderRepository
                .findByDispatchCode(request.getDispatchCode())
                .orElseThrow();
        var ownedSaga = sagaStateLogRepository.findById(work.saga().getId()).orElseThrow();
        requireClaim(ownedSaga, work.claim());
        var rows = jdbc.queryForList(
                "SELECT shipment_id,vehicle_id,driver_id,active_route_version_id,status FROM trip WHERE"
                        + " id=? AND NOT is_deleted",
                trip);
        if (rows.size() != 1
                || !request.getShipmentId()
                        .toString()
                        .equals(rows.get(0).get("shipment_id").toString())
                || !request.getVehicleId()
                        .toString()
                        .equals(rows.get(0).get("vehicle_id").toString())
                || !request.getDriverId()
                        .toString()
                        .equals(rows.get(0).get("driver_id").toString())
                || !route.toString()
                        .equals(java.util.Objects.toString(rows.get(0).get("active_route_version_id"), ""))
                || !"SCHEDULED".equals(rows.get(0).get("status")))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Trip không khớp lệnh điều phối gốc");
        if ("ASSIGNED".equals(order.getStatus()) && trip.equals(order.getTripId()))
            return dispatchOrderMapper.toResponse(order);
        if (!"PROCESSING".equals(order.getStatus()) || Boolean.TRUE.equals(shipment.getIsDeleted()))
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Dispatch state requires reconciliation");
        order.setTripId(trip);
        order.setStatus("ASSIGNED");
        dispatchOrderRepository.save(order);
        shipment.setStatus("DISPATCHED");
        shipment.setAssignedVehicleId(request.getVehicleId());
        shipment.setAssignedDriverId(request.getDriverId());
        shipment.setUpdatedAt(Instant.now());
        shipmentRepository.save(shipment);
        var saga = sagaStateLogRepository.findById(work.saga().getId()).orElseThrow();
        saga.setCurrentStep("COMPLETED");
        saga.setSagaStatus("SUCCEEDED");
        saga.setClaimToken(null);
        saga.setClaimExpiresAt(null);
        saga.setFailureReason(null);
        sagaStateLogRepository.save(saga);
        saveOutboxEvent(
                "DISPATCH_ORDER",
                order.getId(),
                "SHIPMENT_DISPATCHED",
                "ccadro.shipment.dispatched",
                Map.of(
                        "dispatchCode",
                        order.getDispatchCode(),
                        "shipmentId",
                        shipment.getId(),
                        "vehicleId",
                        request.getVehicleId(),
                        "driverId",
                        request.getDriverId()));
        return dispatchOrderMapper.toResponse(order);
    }

    private RestClient boundedClient(String url) {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);
        return internalClients
                .builder(url)
                .requestFactory(factory)
                .messageConverters(converters -> {
                    converters.removeIf(
                            c -> c instanceof org.springframework.http.converter.json.JacksonJsonHttpMessageConverter);
                    converters.add(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(
                            objectMapper));
                })
                .build();
    }

    private UUID verifyActiveRoute(UUID shipmentId, UUID vehicleId) {
        try {
            RestClient routingClient = boundedClient(routingServiceUrl);
            com.ccadro.shipment.dto.ApiResponse<Map<String, Object>> resp = routingClient
                    .get()
                    .uri("/api/v1/routing/versions/{shipmentId}/active", shipmentId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (resp != null && resp.getResult() != null && resp.getResult().get("id") != null) {
                Object metadata = resp.getResult().get("routingMetadataJson");
                if (metadata != null) {
                    var energy = objectMapper.readTree(metadata.toString());
                    String plannedVehicle = energy.path("vehicleId").asText("");
                    if (!plannedVehicle.isBlank() && !plannedVehicle.equals(vehicleId.toString())) {
                        throw new AppException(
                                ErrorCode.INVALID_REQUEST_ARGUMENT,
                                "Xe điều phối khác xe đã dùng tính nhiên liệu; cần lập lại lộ trình cho xe mới");
                    }
                }
                return UUID.fromString(resp.getResult().get("id").toString());
            }
            if (strictRemoteValidation) {
                throw new AppException(
                        ErrorCode.ROUTE_NOT_FOUND,
                        "Đơn hàng " + shipmentId + " chưa có RouteVersion hiệu lực trước khi điều phối");
            }
            return null;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            if (strictRemoteValidation) {
                throw new AppException(
                        ErrorCode.ROUTE_NOT_FOUND,
                        "Không thể xác minh RouteVersion từ Routing Service cho đơn hàng "
                                + shipmentId
                                + ": "
                                + e.getMessage());
            }
            log.info(
                    "Non-strict mode: Chưa có phiên bản lộ trình chủ động cho đơn hàng {} ({})",
                    shipmentId,
                    e.getMessage());
            return null;
        }
    }

    private UUID registerTripWithTrackingService(
            UUID shipmentId, UUID vehicleId, UUID driverId, UUID activeRouteVersionId, String companyCode) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("shipmentId", shipmentId);
            body.put("vehicleId", vehicleId);
            body.put("driverId", driverId);
            body.put("companyCode", companyCode);
            if (activeRouteVersionId != null) {
                body.put("activeRouteVersionId", activeRouteVersionId);
            }

            RestClient trackingClient = boundedClient(trackingServiceUrl);
            com.ccadro.shipment.dto.ApiResponse<Map<String, Object>> response = trackingClient
                    .post()
                    .uri("/api/v1/tracking/trips")
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (response == null
                    || response.getResult() == null
                    || response.getResult().get("id") == null) {
                throw new AppException(
                        ErrorCode.INVALID_REQUEST_ARGUMENT, "Tracking Service không trả về mã chuyến sau khi khởi tạo");
            }
            return UUID.fromString(response.getResult().get("id").toString());
        } catch (Exception e) {
            if (strictRemoteValidation) {
                throw new AppException(
                        ErrorCode.INVALID_REQUEST_ARGUMENT,
                        "Không thể khởi tạo chuyến xe tại Tracking Service cho đơn "
                                + shipmentId
                                + ": "
                                + e.getMessage());
            }
            log.warn(
                    "Non-strict mode: Tracking service chưa ghi nhận chuyến cho đơn {}: {}",
                    shipmentId,
                    e.getMessage());
            return null;
        }
    }

    private void saveOutboxEvent(
            String aggregateType, UUID aggregateId, String eventType, String topic, Map<String, Object> payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            OutboxEvent outboxEvent = OutboxEvent.builder()
                    .aggregateType(aggregateType)
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .kafkaTopic(topic)
                    .payloadJson(json)
                    .status("PENDING")
                    .retryCount(0)
                    .createdAt(Instant.now())
                    .build();
            outboxEventRepository.save(outboxEvent);
        } catch (Exception e) {
            throw new IllegalStateException("Dispatch outbox must commit with the completed assignment", e);
        }
    }
}
