package com.ccadro.tracking.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.tracking.dto.request.CreateTripRequest;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.exception.AppException;
import com.ccadro.tracking.exception.ErrorCode;
import com.ccadro.tracking.exception.ResourceNotFoundException;
import com.ccadro.tracking.repository.TripRepository;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

/**
 * Quản trị vòng đời chuyến xe vận chuyển (Trip Lifecycle Service - UC06, UC07, UC08, UC11): - Khởi
 * tạo chuyến xe từ Saga điều phối (SCHEDULED). - Bắt đầu chuyến đi (EN_ROUTE). - Hoàn thành chuyến
 * đi (COMPLETED).
 */
@Service
@Transactional(readOnly = true)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TripService {

    TripRepository tripRepository;

    @org.springframework.beans.factory.annotation.Autowired
    @lombok.experimental.NonFinal
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    FleetTelemetryService fleetTelemetryService;
    FleetTelemetryStreamService fleetTelemetryStreamService;

    public TripService(TripRepository tripRepository) {
        this(tripRepository, null, null);
    }

    @Autowired
    public TripService(
            TripRepository tripRepository,
            FleetTelemetryService fleetTelemetryService,
            FleetTelemetryStreamService fleetTelemetryStreamService) {
        this.tripRepository = tripRepository;
        this.fleetTelemetryService = fleetTelemetryService;
        this.fleetTelemetryStreamService = fleetTelemetryStreamService;
    }

    public List<Trip> getAllTrips() {
        return getAllTrips(null, false);
    }

    public List<Trip> getAllTrips(String q, boolean includeDeleted) {
        return getAllTrips(q, includeDeleted, null);
    }

    public List<Trip> getAllTrips(String q, boolean includeDeleted, UUID driverId) {
        List<Trip> source = driverId != null ? tripRepository.findByDriverId(driverId) : tripRepository.findAll();
        List<Trip> items = source.stream()
                .filter(trip -> includeDeleted || !Boolean.TRUE.equals(trip.getIsDeleted()))
                .toList();
        return ElasticSearchSupport.filterAndRank(
                items,
                q,
                trip -> List.of(
                        new ElasticSearchSupport.WeightedField(trip.getTripCode(), 4.0),
                        new ElasticSearchSupport.WeightedField(trip.getStatus(), 2.5),
                        new ElasticSearchSupport.WeightedField(
                                trip.getShipmentId() != null
                                        ? trip.getShipmentId().toString()
                                        : null,
                                2.0),
                        new ElasticSearchSupport.WeightedField(
                                trip.getVehicleId() != null
                                        ? trip.getVehicleId().toString()
                                        : null,
                                1.5),
                        new ElasticSearchSupport.WeightedField(
                                trip.getDriverId() != null ? trip.getDriverId().toString() : null, 1.5),
                        new ElasticSearchSupport.WeightedField(trip.getDeletedBy(), 1.0)));
    }

    public Optional<Trip> findTripById(UUID tripId) {
        return tripId == null ? Optional.empty() : tripRepository.findById(tripId);
    }

    @Transactional
    public Trip softDeleteTrip(UUID tripId, String deletedBy) {
        Trip trip = tripRepository
                .findForDeviceTelemetry(tripId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
        if (!java.util.Set.of("COMPLETED", "CANCELLED").contains(trip.getStatus()))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Không xóa chuyến đang giữ nguồn lực; cần xử lý nghiệp vụ trước");
        trip.setIsDeleted(true);
        trip.setDeletedAt(Instant.now());
        trip.setDeletedBy(deletedBy != null && !deletedBy.isBlank() ? deletedBy.trim() : "system");
        trip.setUpdatedAt(Instant.now());
        return tripRepository.save(trip);
    }

    @Transactional
    public Trip restoreTrip(UUID tripId) {
        Trip trip = getTripById(tripId);
        trip.setIsDeleted(false);
        trip.setDeletedAt(null);
        trip.setDeletedBy(null);
        trip.setUpdatedAt(Instant.now());
        return tripRepository.save(trip);
    }

    public Trip getTripById(UUID tripId) {
        return tripRepository
                .findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found: " + tripId));
    }

    @Transactional
    public Trip createOrGetTrip(CreateTripRequest request) {
        Optional<Trip> existing = tripRepository.findByShipmentId(request.getShipmentId());
        if (existing.isPresent()) {
            Trip current = existing.get();
            if (Boolean.TRUE.equals(current.getIsDeleted()))
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "Chuyến cũ đã bị ẩn; cần đối soát trước khi điều phối lại");
            if (!java.util.Objects.equals(current.getVehicleId(), request.getVehicleId())
                    || !java.util.Objects.equals(current.getDriverId(), request.getDriverId())
                    || !java.util.Objects.equals(current.getActiveRouteVersionId(), request.getActiveRouteVersionId()))
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "Chuyến đã có phân công/tuyến khác; cần đối soát");
            return current;
        }

        Trip trip = new Trip();
        trip.setTripCode(TripCodeGenerator.generate(request.getCompanyCode()));
        trip.setShipmentId(request.getShipmentId());
        trip.setVehicleId(request.getVehicleId());
        trip.setDriverId(request.getDriverId());
        trip.setActiveRouteVersionId(request.getActiveRouteVersionId());
        trip.setStatus("SCHEDULED");
        trip.setActualDistanceMeters(BigDecimal.ZERO);
        trip.setCreatedAt(Instant.now());
        trip.setUpdatedAt(Instant.now());
        return tripRepository.save(trip);
    }

    @Transactional
    public Trip startTrip(UUID tripId) {
        Trip trip = getTripById(tripId);
        if ("COMPLETED".equalsIgnoreCase(trip.getStatus())) {
            throw new AppException(ErrorCode.TRIP_ALREADY_COMPLETED);
        }
        trip.setStatus("EN_ROUTE");
        if (trip.getStartTime() == null) {
            trip.setStartTime(Instant.now());
        }
        trip.setUpdatedAt(Instant.now());
        Trip saved = tripRepository.save(trip);
        broadcastLiveState(saved.getId());
        return saved;
    }

    @Transactional
    public Trip completeTrip(UUID tripId, com.ccadro.tracking.dto.request.CompleteTripRequest data) {
        if (data.emptyRunningDistanceKm().compareTo(data.totalDistanceKm()) > 0)
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY, "Km rỗng không được lớn hơn tổng km");
        if (jdbc.queryForList("SELECT id FROM trip WHERE id=? AND NOT is_deleted FOR UPDATE", tripId)
                .isEmpty())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Không tìm thấy chuyến");
        Trip trip = getTripById(tripId);
        if ("COMPLETED".equals(trip.getStatus())) {
            if (trip.getDeclaredDistanceKm() != null
                    && trip.getDeclaredDistanceKm().compareTo(data.totalDistanceKm()) == 0
                    && trip.getEmptyRunningDistanceKm() != null
                    && trip.getEmptyRunningDistanceKm().compareTo(data.emptyRunningDistanceKm()) == 0) return trip;
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Chuyến đã đóng; km không được tự ghi đè");
        }
        if (!"DELIVERED".equals(trip.getStatus()) || trip.getStartTime() == null)
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Cần xuất phát và xác nhận giao hàng trước khi kết thúc cả chuyến");
        var pods = jdbc.queryForList(
                "SELECT actual_distance_km FROM proof_of_delivery WHERE trip_id=? AND shipment_id=?",
                tripId,
                trip.getShipmentId());
        if (pods.isEmpty())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Thiếu ePOD đúng vận đơn");
        Object deliveryKm = pods.get(0).get("actual_distance_km");
        if (deliveryKm != null && new BigDecimal(deliveryKm.toString()).compareTo(data.totalDistanceKm()) > 0)
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    "Tổng km không được nhỏ hơn km đã khai lúc giao");
        trip.setDeclaredDistanceKm(data.totalDistanceKm());
        trip.setEmptyRunningDistanceKm(data.emptyRunningDistanceKm());
        trip.setStatus("COMPLETED");
        trip.setArrivalStatus("DELIVERED");
        trip.setEndTime(Instant.now());
        trip.setUpdatedAt(Instant.now());
        Trip saved = tripRepository.saveAndFlush(trip);
        jdbc.update("UPDATE shipment SET status='COMPLETED',updated_at=NOW(6) WHERE id=?", trip.getShipmentId());
        jdbc.update("UPDATE dispatch_order SET status='COMPLETED' WHERE trip_id=? AND status='ASSIGNED'", tripId);
        jdbc.update(
                "UPDATE vehicle SET status='AVAILABLE' WHERE id=? AND status IN ('ASSIGNED','IN_TRANSIT')"
                        + " AND NOT EXISTS (SELECT 1 FROM trip WHERE vehicle_id=? AND id<>? AND status IN"
                        + " ('SCHEDULED','EN_ROUTE','DELIVERED') AND NOT is_deleted)",
                trip.getVehicleId(),
                trip.getVehicleId(),
                tripId);
        jdbc.update(
                "UPDATE driver SET status='AVAILABLE' WHERE id=? AND status IN ('ASSIGNED','ON_TRIP') AND"
                        + " NOT EXISTS (SELECT 1 FROM trip WHERE driver_id=? AND id<>? AND status IN"
                        + " ('SCHEDULED','EN_ROUTE','DELIVERED') AND NOT is_deleted)",
                trip.getDriverId(),
                trip.getDriverId(),
                tripId);
        broadcastLiveState(saved.getId());
        return saved;
    }

    private void broadcastLiveState(UUID tripId) {
        if (fleetTelemetryService != null && fleetTelemetryStreamService != null && tripId != null) {
            fleetTelemetryService
                    .getLiveSnapshotForTrip(tripId)
                    .ifPresent(fleetTelemetryStreamService::broadcastUpdate);
        }
    }
}
