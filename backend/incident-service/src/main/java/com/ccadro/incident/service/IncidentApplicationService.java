package com.ccadro.incident.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.incident.dto.request.DemeritReviewRequest;
import com.ccadro.incident.dto.request.ExceptionResolutionRequest;
import com.ccadro.incident.dto.request.FieldIncidentCreateRequest;
import com.ccadro.incident.dto.response.DriverDemeritSummaryResponse;
import com.ccadro.incident.dto.response.FieldIncidentResponse;
import com.ccadro.incident.entity.DemeritRecord;
import com.ccadro.incident.entity.ExceptionResolution;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@PreAuthorize(ServicePermissions.ADMIN)
public class IncidentApplicationService {
    FieldIncidentService fieldIncidentService;
    IncidentActorAccess access;

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public List<FieldIncidentResponse> getAll(String q, boolean includeDeleted, ServiceActor caller) {
        UUID own = access.driverFilter(caller.username(), caller.scope());
        return fieldIncidentService.getAllIncidents(q, own == null && includeDeleted, own);
    }

    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public FieldIncidentResponse softDelete(UUID id, ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        return fieldIncidentService.softDeleteIncident(id, caller.username());
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public FieldIncidentResponse restore(UUID id, ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        return fieldIncidentService.restoreIncident(id);
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public FieldIncidentResponse getById(UUID id, ServiceActor caller) {
        var result = fieldIncidentService.getIncidentById(id);
        access.requireOwner(result.getDriverId(), result.getTripId(), caller.username(), caller.scope());
        return result;
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public List<FieldIncidentResponse> getByTripId(UUID tripId, ServiceActor caller) {
        access.requireTrip(tripId, caller.username(), caller.scope());
        return fieldIncidentService.getIncidentsByTripId(tripId);
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public FieldIncidentResponse create(FieldIncidentCreateRequest request, ServiceActor caller) {
        access.requireOwner(request.getDriverId(), request.getTripId(), caller.username(), caller.scope());
        return fieldIncidentService.createIncident(request);
    }

    @PreAuthorize(ServicePermissions.SAFETY)
    public ExceptionResolution resolveIncident(
            UUID incidentId, ExceptionResolutionRequest request, ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        request.setReviewedBy(caller.username());
        return fieldIncidentService.resolveIncident(incidentId, request);
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public List<ExceptionResolution> getResolutions(UUID incidentId, ServiceActor caller) {
        var report = fieldIncidentService.getIncidentById(incidentId);
        access.requireOwner(report.getDriverId(), report.getTripId(), caller.username(), caller.scope());
        return fieldIncidentService.getResolutionsByIncidentId(incidentId);
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public List<DemeritRecord> getDemerits(UUID driverId, ServiceActor caller) {
        access.requireOwner(driverId, null, caller.username(), caller.scope());
        return fieldIncidentService.getDemeritsByDriverId(driverId);
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public DriverDemeritSummaryResponse getDriverDemeritSummary(UUID driverId, ServiceActor caller) {
        access.requireOwner(driverId, null, caller.username(), caller.scope());
        return fieldIncidentService.getDriverDemeritSummary(driverId);
    }

    @PreAuthorize(ServicePermissions.SAFETY)
    public DemeritRecord reviewDemerit(UUID demeritId, DemeritReviewRequest request, ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        request.setReviewedBy(caller.username());
        return fieldIncidentService.reviewDemeritRecord(demeritId, request);
    }
}
