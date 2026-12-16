package com.ccadro.tracking.service;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.tracking.controller.dto.IngestTelemetryRequest;
import com.ccadro.tracking.dto.request.RerouteApprovalRequest;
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
}
