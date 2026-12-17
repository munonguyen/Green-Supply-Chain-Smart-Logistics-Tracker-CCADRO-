package com.ccadro.tracking.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.utils.TextSearchUtils;
import com.ccadro.tracking.dto.request.CompleteTripRequest;
import com.ccadro.tracking.dto.request.CreateTripRequest;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.exception.AppException;
import com.ccadro.tracking.exception.ErrorCode;
import com.ccadro.tracking.exception.ResourceNotFoundException;
import com.ccadro.tracking.repository.TripRepository;
import com.ccadro.tracking.repository.custom.TripRepositoryCustom;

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
    private final TripRepositoryCustom queries;

    TripRepository tripRepository;

    FleetTelemetryService fleetTelemetryService;
    FleetTelemetryStreamService fleetTelemetryStreamService;

    public TripService(TripRepository tripRepository) {
        this(tripRepository, null, null, null);
    }

    @Autowired
    public TripService(
            TripRepository tripRepository,
            FleetTelemetryService fleetTelemetryService,
            FleetTelemetryStreamService fleetTelemetryStreamService,
            TripRepositoryCustom queries) {
        this.tripRepository = tripRepository;
        this.fleetTelemetryService = fleetTelemetryService;
        this.fleetTelemetryStreamService = fleetTelemetryStreamService;
        this.queries = queries;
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
        return TextSearchUtils.filterAndRank(
                items,
                q,
                trip -> List.of(
                        new TextSearchUtils.WeightedField(trip.getTripCode(), 4.0),
                        new TextSearchUtils.WeightedField(trip.getStatus(), 2.5),
                        new TextSearchUtils.WeightedField(
                                trip.getShipmentId() != null
                                        ? trip.getShipmentId().toString()
                                        : null,
                                2.0),
                        new TextSearchUtils.WeightedField(
                                trip.getVehicleId() != null
                                        ? trip.getVehicleId().toString()
                                        : null,
                                1.5),
                        new TextSearchUtils.WeightedField(
                                trip.getDriverId() != null ? trip.getDriverId().toString() : null, 1.5),
                        new TextSearchUtils.WeightedField(trip.getDeletedBy(), 1.0)));
    }

    public Optional<Trip> findTripById(UUID tripId) {
        return tripId == null ? Optional.empty() : tripRepository.findById(tripId);
    }

    @Transactional
    public Trip softDeleteTrip(UUID tripId, String deletedBy) {
        Trip trip = tripRepository
                .findForDeviceTelemetry(tripId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!Set.of("COMPLETED", "CANCELLED").contains(trip.getStatus()))
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Không xóa chuyến đang giữ nguồn lực; cần xử lý nghiệp vụ trước");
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
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Chuyến cũ đã bị ẩn; cần đối soát trước khi điều phối lại");
            if (!Objects.equals(current.getVehicleId(), request.getVehicleId())
                    || !Objects.equals(current.getDriverId(), request.getDriverId())
                    || !Objects.equals(current.getActiveRouteVersionId(), request.getActiveRouteVersionId()))
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Chuyến đã có phân công/tuyến khác; cần đối soát");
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
    public Trip completeTrip(UUID tripId, CompleteTripRequest data) {
        if (data.emptyRunningDistanceKm().compareTo(data.totalDistanceKm()) > 0)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Km rỗng không được lớn hơn tổng km");
        if (queries.lockTrip(tripId).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến");
        Trip trip = getTripById(tripId);
        if ("COMPLETED".equals(trip.getStatus())) {
            if (trip.getDeclaredDistanceKm() != null
                    && trip.getDeclaredDistanceKm().compareTo(data.totalDistanceKm()) == 0
                    && trip.getEmptyRunningDistanceKm() != null
                    && trip.getEmptyRunningDistanceKm().compareTo(data.emptyRunningDistanceKm()) == 0) return trip;
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chuyến đã đóng; km không được tự ghi đè");
        }
        if (!"DELIVERED".equals(trip.getStatus()) || trip.getStartTime() == null)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cần xuất phát và xác nhận giao hàng trước khi kết thúc cả chuyến");
        var pods = queries.findProofOfDelivery(tripId, trip.getShipmentId());
        if (pods.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Thiếu ePOD đúng vận đơn");
        Object deliveryKm = pods.get(0).get("actual_distance_km");
        if (deliveryKm != null && new BigDecimal(deliveryKm.toString()).compareTo(data.totalDistanceKm()) > 0)
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "Tổng km không được nhỏ hơn km đã khai lúc giao");
        trip.setDeclaredDistanceKm(data.totalDistanceKm());
        trip.setEmptyRunningDistanceKm(data.emptyRunningDistanceKm());
        trip.setStatus("COMPLETED");
        trip.setArrivalStatus("DELIVERED");
        trip.setEndTime(Instant.now());
        trip.setUpdatedAt(Instant.now());
        Trip saved = tripRepository.saveAndFlush(trip);
        queries.updateShipment(trip.getShipmentId());
        queries.updateDispatchOrder(tripId);
        queries.updateVehicle(trip.getVehicleId(), trip.getVehicleId(), tripId);
        queries.updateDriver(trip.getDriverId(), trip.getDriverId(), tripId);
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
