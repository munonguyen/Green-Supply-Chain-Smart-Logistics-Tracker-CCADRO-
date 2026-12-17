package com.ccadro.asset.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import jakarta.validation.constraints.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.asset.dto.request.ContainerTelemetryUpdateRequest;
import com.ccadro.asset.dto.response.DeviceConnection;
import com.ccadro.asset.dto.response.DeviceForward;
import com.ccadro.asset.dto.response.DeviceRouteLink;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.ContainerRepository;
import com.ccadro.asset.repository.custom.ContainerDeviceRepositoryCustom;
import com.ccadro.database.utils.SqlValues;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ContainerDeviceService {
    private final ContainerDeviceRepositoryCustom queries;

    private final ContainerRepository containers;
    private final ContainerService containerService;
    private final ObjectMapper json;

    public record Configure(
            @NotBlank @Size(max = 100) @Pattern(regexp = "[a-zA-Z0-9_.:-]+") String deviceId,
            @NotBlank @Size(max = 100) String label,
            @NotBlank @Size(max = 500) String reason) {}

    public record Packet(
            @NotNull UUID eventId,
            @NotNull Instant observedAt,
            @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @NotNull @DecimalMin("0") @DecimalMax("150") BigDecimal speedKmh,
            BigDecimal supplyAirTempC,
            BigDecimal returnAirTempC,
            BigDecimal reeferSetPointTempC,
            @Size(max = 50) String reeferTemperatureAlarmStatus,
            @DecimalMin("0") @DecimalMax("100") BigDecimal humidityPct,
            @DecimalMin("0") @DecimalMax("50") BigDecimal shockG,
            @Min(0) @Max(100) Integer batteryPct,
            @Size(max = 40) String eSealStatus,
            @Min(0) @Max(100) Integer eSealIntegrityPct) {
        public Packet(
                UUID eventId, Instant observedAt, BigDecimal latitude, BigDecimal longitude, BigDecimal speedKmh) {
            this(
                    eventId,
                    observedAt,
                    latitude,
                    longitude,
                    speedKmh,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null);
        }
    }

    public record State(
            DeviceConnection connection, DeviceRouteLink route, DeviceForward latestPacket, String linkageIssue) {}

    public record Configured(State state, String deviceKey, String ingestPath) {}

    public record Receipt(UUID eventId, boolean duplicate, String trackingStatus) {}

    public State state(String code) {
        var container = containers
                .findByContainerCode(code)
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));
        var connections = queries.findContainerDeviceConnection(code);
        DeviceRouteLink route = route(code);
        var forwards = queries.findContainerDevicePacket(code);
        String issue = container.getAssignedShipmentId() == null
                ? "Chưa liên kết ID vận đơn; mã vận đơn hiển thị chưa đủ để gắn định tuyến."
                : container.getAssignedVehicleId() == null || container.getAssignedDriverId() == null
                        ? "Chưa liên kết đủ xe và tài xế."
                        : route == null ? "Chưa có chuyến EN_ROUTE/DELAYED với tuyến hiệu lực khớp phân công." : null;
        return new State(
                connections.isEmpty() ? null : connections.get(0),
                route,
                forwards.isEmpty() ? null : forwards.get(0),
                issue);
    }

    @Transactional
    public Configured configure(String code, Configure request, String actor) {
        var container = containers
                .findForControlUpdate(code)
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));
        if (Boolean.TRUE.equals(container.getIsDeleted())) throw new AppException(ErrorCode.CONTAINER_NOT_FOUND);
        if (Boolean.TRUE.equals(queries.existsContainerDeviceConnection(request.deviceId(), code))) {
            throw bad("Mã thiết bị đã được gắn cho container khác.");
        }
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        String key = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        queries.insertContainerDeviceConnection(
                code, request.deviceId(), request.label().trim(), hash(key), actor);
        queries.insertContainerDispatchNote(
                code,
                "Cấu hình thiết bị " + request.deviceId() + ". Lý do: "
                        + request.reason().trim(),
                actor);
        return new Configured(state(code), key, "/api/v1/assets/device-ingest/" + request.deviceId());
    }

    public record LinkTrip(@NotNull UUID tripId, @NotBlank @Size(max = 500) String reason) {}

    @Transactional
    public State linkTrip(String code, LinkTrip request, String actor) {
        var container = containers
                .findForControlUpdate(code)
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));
        if (!"IN_TRANSIT".equals(container.getStatus().name())) {
            throw bad("Chỉ đối soát liên kết cho container đang vận chuyển. Chuyến mới cần dùng bước Phân công.");
        }
        var trips = queries.lockTrip(request.tripId());
        if (trips.size() != 1) throw bad("Chưa có chuyến đang chạy với xe, tài xế và tuyến hiệu lực hợp lệ.");
        var trip = trips.get(0);
        String assignedCode = container.getAssignedShipmentCode();
        if ((container.getAssignedShipmentId() == null
                        && assignedCode != null
                        && !assignedCode.isBlank()
                        && !assignedCode.trim().equalsIgnoreCase((String) trip.get("shipment_code")))
                || (trip.get("container_id") != null
                        && !trip.get("container_id").equals(container.getId()))) {
            throw bad("Chuyến không khớp vận đơn hoặc vận đơn đã gắn với container khác.");
        }
        if ((container.getAssignedShipmentId() != null
                        && !container.getAssignedShipmentId().equals(trip.get("shipment_id")))
                || (container.getAssignedVehicleId() != null
                        && !container.getAssignedVehicleId().equals(trip.get("vehicle_id")))
                || (container.getAssignedDriverId() != null
                        && !container.getAssignedDriverId().equals(trip.get("driver_id")))) {
            throw bad("Chuyến không khớp ID đã phân công. Cần xử lý đổi phân công theo nghiệp vụ trước khi liên kết.");
        }
        if (Boolean.TRUE.equals(queries.existsContainer(
                code, trip.get("shipment_id"), trip.get("vehicle_id"), trip.get("driver_id")))) {
            throw bad("Chuyến đã gắn với container đang hoạt động khác.");
        }
        container.setAssignedShipmentId(SqlValues.uuid(trip.get("shipment_id")));
        container.setAssignedShipmentCode((String) trip.get("shipment_code"));
        container.setAssignedVehicleId(SqlValues.uuid(trip.get("vehicle_id")));
        container.setVehicleLicensePlate((String) trip.get("plate_number"));
        container.setAssignedDriverId(SqlValues.uuid(trip.get("driver_id")));
        container.setDriverName((String) trip.get("full_name"));
        container.setDriverPhone((String) trip.get("phone"));
        container.setOriginName((String) trip.get("origin_name"));
        container.setDestinationName((String) trip.get("destination_name"));
        containers.saveAndFlush(container);
        queries.insertContainerDispatchNoteForLinkTrip(
                code,
                "Đối soát ID chuyến " + request.tripId() + ". Lý do: "
                        + request.reason().trim(),
                actor);
        return state(code);
    }

    @Transactional
    public State disable(String code, String actor) {
        queries.updateContainerDeviceConnection(code);
        queries.insertContainerDispatchNoteForDisable(code, actor);
        return state(code);
    }

    @Transactional
    public Receipt receive(String deviceId, String key, Packet packet) {
        // Same lock order as dispatch/profile: container first, device configuration second.
        var codes = queries.findContainerDeviceConnectionForReceive(deviceId);
        if (codes.size() != 1 || key == null || key.length() > 128) throw unauthenticated();
        var container = containers.findForControlUpdate(codes.get(0)).orElseThrow(this::unauthenticated);
        var credentials = queries.lockContainerDeviceConnection(deviceId, container.getContainerCode());
        if (credentials.size() != 1
                || !MessageDigest.isEqual(
                        hash(key).getBytes(StandardCharsets.UTF_8),
                        credentials.get(0).getBytes(StandardCharsets.UTF_8))
                || Boolean.TRUE.equals(container.getIsDeleted())) {
            throw unauthenticated();
        }
        String code = container.getContainerCode();
        var existing = queries.findContainerDevicePacketForReceive(packet.eventId());
        String payload;
        try {
            payload = json.writeValueAsString(packet);
        } catch (Exception error) {
            throw bad("Gói tin không hợp lệ.");
        }
        if (!existing.isEmpty()) {
            var old = existing.get(0);
            try {
                if (!old.get("code").equals(code)
                        || !old.get("device").equals(deviceId)
                        || !json.readTree(old.get("payload")).equals(json.readTree(payload))) {
                    throw bad("eventId đã dùng cho dữ liệu khác.");
                }
            } catch (JsonProcessingException error) {
                throw bad("Không đọc được gói tin cũ.");
            }
            return new Receipt(packet.eventId(), true, old.get("status"));
        }
        Instant now = Instant.now();
        if (packet.observedAt().isBefore(now.minusSeconds(600))
                || packet.observedAt().isAfter(now.plusSeconds(30))) {
            throw bad("Thời điểm GPS phải trong 10 phút gần nhất và không vượt quá 30 giây tương lai.");
        }
        var previous = queries.findLatestRecordedTimestamp(code);
        if (!previous.isEmpty()
                && previous.get(0).isPresent()
                && !packet.observedAt().isAfter(previous.get(0).get())) {
            throw bad("Gói tin GPS cũ hoặc trùng thời điểm. Dùng lại eventId cũ khi gửi lại.");
        }
        DeviceRouteLink route = route(code);
        String status = route == null ? "CONTAINER_ONLY" : "PENDING";
        queries.insertContainerDevicePacket(
                packet.eventId(),
                code,
                deviceId,
                Timestamp.from(packet.observedAt()),
                route == null ? null : route.tripId(),
                route == null ? null : container.getAssignedVehicleId(),
                route == null ? null : route.routeVersionId(),
                payload,
                status);
        containerService.updateTelemetry(
                code,
                ContainerTelemetryUpdateRequest.builder()
                        .lastLatitude(packet.latitude())
                        .lastLongitude(packet.longitude())
                        .speedKmh(packet.speedKmh())
                        .supplyAirTempC(packet.supplyAirTempC())
                        .returnAirTempC(packet.returnAirTempC())
                        .reeferSetPointTempC(packet.reeferSetPointTempC())
                        .reeferTemperatureAlarmStatus(packet.reeferTemperatureAlarmStatus())
                        .humidityPct(packet.humidityPct())
                        .shockG(packet.shockG())
                        .batteryPct(packet.batteryPct())
                        .eSealStatus(packet.eSealStatus())
                        .eSealIntegrityPct(packet.eSealIntegrityPct())
                        .build(),
                packet.observedAt());
        queries.updateContainerDeviceConnectionForReceive(Timestamp.from(packet.observedAt()), code);
        return new Receipt(packet.eventId(), false, status);
    }

    private DeviceRouteLink route(String code) {
        var links = queries.findTrip(code);
        return links.size() == 1 ? links.get(0) : null;
    }

    private String hash(String key) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private AppException bad(String message) {
        return new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, message);
    }

    private AppException unauthenticated() {
        return new AppException(ErrorCode.UNAUTHENTICATED);
    }
}
