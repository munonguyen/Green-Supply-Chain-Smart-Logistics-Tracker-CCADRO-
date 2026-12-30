package com.ccadro.shipment.saga;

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
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/**
 * Trip Dispatch Orchestration Saga (UC06): Quản lý giao dịch phân tán giữa 4 Microservices
 * (Shipment, Asset, Routing, Tracking) Giữ chỗ xe, tài xế và chuyến cùng giao dịch MySQL với lệnh điều
 * phối.
 */
@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TripDispatchSagaOrchestrator {

  final ShipmentRepository shipmentRepository;
  final DispatchOrderRepository dispatchOrderRepository;
  final SagaStateLogRepository sagaStateLogRepository;
  final OutboxEventRepository outboxEventRepository;
  final DispatchReservation dispatchReservation;
  final DispatchOrderMapper dispatchOrderMapper;
  final ObjectMapper objectMapper;
  final SharedDatabaseTripRegistration tripRegistration;
  @org.springframework.beans.factory.annotation.Autowired
  RestClient.Builder routingClientBuilder;

  @Value("${services.routing.url:http://localhost:8083}")
  String routingServiceUrl = "http://localhost:8083";

  @Value("${ccadro.dispatch.strict-remote-validation:true}")
  boolean strictRemoteValidation = true;

  @Transactional
  public DispatchOrderResponse executeDispatchSaga(DispatchOrderRequest request) {
    Shipment shipment =
        shipmentRepository
            .findForDispatch(request.getShipmentId())
            .orElseThrow(() -> new AppException(ErrorCode.SHIPMENT_NOT_FOUND));

    if (Boolean.TRUE.equals(shipment.getIsDeleted())) {
      throw new AppException(ErrorCode.SHIPMENT_NOT_FOUND);
    }

    if ("DISPATCHED".equalsIgnoreCase(shipment.getStatus())
        || dispatchOrderRepository.existsByShipmentIdAndStatusNotIn(
            shipment.getId(), java.util.List.of("FAILED", "CANCELLED"))) {
      throw new AppException(ErrorCode.SHIPMENT_ALREADY_DISPATCHED);
    }

    if (dispatchOrderRepository.existsByDispatchCode(request.getDispatchCode())) {
      throw new AppException(
          ErrorCode.INVALID_REQUEST_ARGUMENT,
          "Mã lệnh điều phối đã tồn tại: " + request.getDispatchCode());
    }

    // Bước 1: Khởi tạo bản ghi Saga Log & Dispatch Order tạm thời
    SagaStateLog sagaLog =
        SagaStateLog.builder()
            .sagaType("TRIP_DISPATCH_SAGA_UC06")
            .shipmentId(shipment.getId())
            .vehicleId(request.getVehicleId())
            .driverId(request.getDriverId())
            .currentStep("STEP_1_RESERVE_ASSET")
            .sagaStatus("STARTED")
            .build();
    sagaStateLogRepository.save(sagaLog);

    DispatchOrder dispatchOrder = dispatchOrderMapper.toEntity(request);
    dispatchOrder.setStatus("PROCESSING");
    dispatchOrder.setDispatchedAt(Instant.now());

    try {
      UUID containerId =
          dispatchReservation.reserve(shipment, request.getVehicleId(), request.getDriverId());
      if (request.getContainerId() != null && !request.getContainerId().equals(containerId)) {
        throw new AppException(
            ErrorCode.INVALID_REQUEST_ARGUMENT, "Container không khớp phân công của vận đơn");
      }
      dispatchOrder.setContainerId(containerId);
      dispatchOrderRepository.save(dispatchOrder);

      sagaLog.setCurrentStep("STEP_2_LOCK_ROUTE");
      sagaStateLogRepository.save(sagaLog);

      // Bước 3: Xác minh hoặc gán phiên bản lộ trình (Routing Service)
      UUID activeRouteVersionId = verifyActiveRoute(shipment.getId(), request.getVehicleId());

      sagaLog.setCurrentStep("STEP_3_CREATE_TRIP");
      sagaStateLogRepository.save(sagaLog);

      // Bước 4: Khởi tạo chuyến xe tại Tracking Service
      UUID tripId =
          tripRegistration.register(shipment.getId(), request.getVehicleId(), request.getDriverId(), activeRouteVersionId);

      if (tripId == null || activeRouteVersionId == null) {
        throw new AppException(
            ErrorCode.INVALID_REQUEST_ARGUMENT,
            "Cần tuyến hiệu lực và xác nhận tạo chuyến trước khi phát lệnh");
      }

      // Bước 5: Hoàn tất thành công (SUCCEEDED)
      if (activeRouteVersionId != null) {
        dispatchOrder.setAssignedRouteVersionId(activeRouteVersionId);
      }
      dispatchOrder.setTripId(tripId);
      dispatchOrder.setStatus("ASSIGNED");
      dispatchOrderRepository.save(dispatchOrder);

      shipment.setStatus("DISPATCHED");
      shipment.setAssignedVehicleId(request.getVehicleId());
      shipment.setAssignedDriverId(request.getDriverId());
      shipment.setUpdatedAt(Instant.now());
      shipmentRepository.save(shipment);

      sagaLog.setCurrentStep("COMPLETED");
      sagaLog.setSagaStatus("SUCCEEDED");
      sagaStateLogRepository.save(sagaLog);

      // Lưu sự kiện vào Transactional Outbox (Chống lỗi Dual-Write)
      saveOutboxEvent(
          "DISPATCH_ORDER",
          dispatchOrder.getId(),
          "SHIPMENT_DISPATCHED",
          "ccadro.shipment.dispatched",
          Map.of(
              "dispatchCode", dispatchOrder.getDispatchCode(),
              "shipmentId", shipment.getId(),
              "vehicleId", request.getVehicleId(),
              "driverId", request.getDriverId()));

      return dispatchOrderMapper.toResponse(dispatchOrder);

    } catch (Exception ex) {
      log.error(
          "Saga TRIP_DISPATCH_SAGA_UC06 thất bại tại bước {}: {}",
          sagaLog.getCurrentStep(),
          ex.getMessage());
      if (ex instanceof AppException appException) {
        throw appException;
      }
      throw new AppException(
          ErrorCode.INVALID_REQUEST_ARGUMENT, "Lỗi điều phối Saga: " + ex.getMessage());
    }
  }

  private UUID verifyActiveRoute(UUID shipmentId, UUID vehicleId) {
    try {
      var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
      factory.setConnectTimeout(3000); factory.setReadTimeout(5000);
      RestClient routingClient = routingClientBuilder.clone().baseUrl(routingServiceUrl).requestFactory(factory).build();
      com.ccadro.shipment.dto.ApiResponse<Map<String, Object>> resp =
          routingClient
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

  private void saveOutboxEvent(
      String aggregateType,
      UUID aggregateId,
      String eventType,
      String topic,
      Map<String, Object> payload) {
    try {
      String json = objectMapper.writeValueAsString(payload);
      OutboxEvent outboxEvent =
          OutboxEvent.builder()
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
      log.error("Không thể ghi Outbox Event: {}", e.getMessage());
    }
  }
}
