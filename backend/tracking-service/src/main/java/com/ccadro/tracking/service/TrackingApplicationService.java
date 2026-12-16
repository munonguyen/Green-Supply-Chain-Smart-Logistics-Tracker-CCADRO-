package com.ccadro.tracking.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.tracking.controller.dto.IngestTelemetryRequest;
import com.ccadro.tracking.dto.request.RerouteApprovalRequest;
import com.ccadro.tracking.dto.response.DeviationAlertResponse;
import com.ccadro.tracking.dto.response.LiveFleetTelemetryResponse;
import com.ccadro.tracking.dto.response.RerouteCalculationOutcome;
import com.ccadro.tracking.dto.response.RerouteProposalResponse;
import com.ccadro.tracking.dto.response.TelemetryResponse;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.mapper.TrackingMapper;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TrackingApplicationService {

    TrackingService trackingService;
    TrackingMapper trackingMapper;
    DriverTripAccess driverAccess;

    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.DRIVER)
    public TelemetryResponse ingestTelemetry(IngestTelemetryRequest request, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(request.getTripId(), caller.username());
        TelemetryResponse response = trackingMapper.toTelemetryResponse(trackingService.ingestTelemetry(request));
        trackingService.findTripById(request.getTripId()).ifPresent(trip -> {
            if (trip.getDistanceToDestinationMeters() != null) {
                response.setDistanceToDestinationMeters(
                        trip.getDistanceToDestinationMeters().doubleValue());
            }
            response.setArrivalStatus(trip.getArrivalStatus());
            response.setArrivedAtDestination("ARRIVED_AT_DESTINATION".equalsIgnoreCase(trip.getArrivalStatus())
                    || "DELIVERED".equalsIgnoreCase(trip.getArrivalStatus())
                    || trip.getArrivedAt() != null);
        });
        return response;
    }

    @PreAuthorize(ServicePermissions.DRIVER_OPERATIONS)
    public Trip completeTrip(
            UUID tripId, com.ccadro.tracking.dto.request.CompleteTripRequest data, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return trackingService.completeTrip(tripId, data);
    }

    @PreAuthorize(ServicePermissions.OPERATIONS)
    public RerouteProposalResponse decideRerouteProposal(
            UUID proposalId, RerouteApprovalRequest request, ServiceActor caller) {
        return trackingService.decideRerouteProposal(proposalId, request);
    }

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public List<Trip> getAllTrips(String q, boolean includeDeleted, UUID driverId, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope()))
            return trackingService.getAllTrips(q, false, driverAccess.resolve(caller.username()));
        return trackingService.getAllTrips(q, includeDeleted, driverId);
    }

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public List<LiveFleetTelemetryResponse> getLiveFleetTelemetry(
            String customerId, String q, UUID driverId, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverId = driverAccess.resolve(caller.username());
        return trackingService.getLiveFleetTelemetry(customerId, q, driverId);
    }

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public LiveFleetTelemetryResponse getLiveTripTelemetry(UUID tripId, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return trackingService.getLiveTripTelemetry(tripId);
    }

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public Trip getTrip(UUID tripId, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return trackingService.getTripById(tripId);
    }

    @PreAuthorize(ServicePermissions.DRIVER)
    public Trip startTrip(UUID tripId, ServiceActor caller) {
        return driverAccess.start(tripId, caller.username(), caller.scope());
    }

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public List<TelemetryResponse> getTelemetryHistory(UUID tripId, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return trackingService.getTelemetryHistory(tripId).stream()
                .map(trackingMapper::toTelemetryResponse)
                .toList();
    }

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public List<DeviationAlertResponse> getAlerts(UUID tripId, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return trackingMapper.toDeviationAlertResponseList(trackingService.getAlerts(tripId));
    }

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public List<RerouteProposalResponse> getProposals(UUID tripId, ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return trackingService.getProposalResponses(tripId);
    }

    @PreAuthorize(ServicePermissions.OPERATIONS)
    public RerouteCalculationOutcome calculateRoadReroute(UUID tripId) {
        var proposal = trackingService.calculateRoadReroute(tripId);
        String message = proposal.isPresent()
                ? "Đã tính đề xuất từ đường thực"
                : "Chưa có phương án đạt ngưỡng lợi ích hoặc chuyến chưa chạy";
        return new RerouteCalculationOutcome(message, proposal.orElse(null));
    }
}
