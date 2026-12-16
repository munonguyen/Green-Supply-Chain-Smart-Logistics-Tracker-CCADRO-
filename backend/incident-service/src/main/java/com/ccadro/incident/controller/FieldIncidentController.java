package com.ccadro.incident.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.incident.dto.ApiResponse;
import com.ccadro.incident.dto.request.DemeritReviewRequest;
import com.ccadro.incident.dto.request.ExceptionResolutionRequest;
import com.ccadro.incident.dto.request.FieldIncidentCreateRequest;
import com.ccadro.incident.dto.response.DriverDemeritSummaryResponse;
import com.ccadro.incident.dto.response.FieldIncidentResponse;
import com.ccadro.incident.entity.DemeritRecord;
import com.ccadro.incident.entity.ExceptionResolution;
import com.ccadro.incident.service.FieldIncidentService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/incidents")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Field Incidents & Exceptions",
        description = "UC16, UC17, UC18 - Logistics exception handling and driver demerit governance (BRULE-17,"
                + " BRULE-18)")
@PreAuthorize(ServicePermissions.ADMIN)
public class FieldIncidentController {

    FieldIncidentService fieldIncidentService;
    com.ccadro.incident.service.IncidentActorAccess access;

    @GetMapping
    @Operation(summary = "List all field incidents with Elastic search (?q=) and soft-delete filter")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<FieldIncidentResponse>> getAll(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal ServiceActor caller) {
        UUID own = access.driverFilter(caller.username(), caller.scope());
        return ApiResponse.success(fieldIncidentService.getAllIncidents(q, own == null && includeDeleted, own));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft delete field incident")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<FieldIncidentResponse> softDelete(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        return ApiResponse.success(
                "Đã xóa mềm báo cáo sự cố", fieldIncidentService.softDeleteIncident(id, caller.username()));
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Restore soft-deleted field incident")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<FieldIncidentResponse> restore(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        return ApiResponse.success("Đã khôi phục báo cáo sự cố", fieldIncidentService.restoreIncident(id));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get field incident by ID")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<FieldIncidentResponse> getById(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        var result = fieldIncidentService.getIncidentById(id);
        access.requireOwner(result.getDriverId(), result.getTripId(), caller.username(), caller.scope());
        return ApiResponse.success(result);
    }

    @GetMapping("/trips/{tripId}")
    @Operation(summary = "Get field incidents by trip ID")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<FieldIncidentResponse>> getByTripId(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        access.requireTrip(tripId, caller.username(), caller.scope());
        return ApiResponse.success(fieldIncidentService.getIncidentsByTripId(tripId));
    }

    @PostMapping
    @Operation(summary = "Report a new field incident (UC16, BRULE-17)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<FieldIncidentResponse> create(
            @Valid @RequestBody FieldIncidentCreateRequest request, @AuthenticationPrincipal ServiceActor caller) {
        access.requireOwner(request.getDriverId(), request.getTripId(), caller.username(), caller.scope());
        return ApiResponse.success(
                "Báo cáo sự cố hiện trường thành công", fieldIncidentService.createIncident(request));
    }

    @PostMapping("/{incidentId}/resolve")
    @Operation(summary = "Supervisor resolves a field incident (UC17, BRULE-17)")
    @PreAuthorize(ServicePermissions.SAFETY)
    public ApiResponse<ExceptionResolution> resolveIncident(
            @PathVariable UUID incidentId,
            @Valid @RequestBody ExceptionResolutionRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        request.setReviewedBy(caller.username());
        return ApiResponse.success(
                "Thẩm định và xử lý sự cố hiện trường thành công",
                fieldIncidentService.resolveIncident(incidentId, request));
    }

    @GetMapping("/{incidentId}/resolutions")
    @Operation(summary = "Get exception resolutions by incident ID (UC17)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<ExceptionResolution>> getResolutions(
            @PathVariable UUID incidentId, @AuthenticationPrincipal ServiceActor caller) {
        var report = fieldIncidentService.getIncidentById(incidentId);
        access.requireOwner(report.getDriverId(), report.getTripId(), caller.username(), caller.scope());
        return ApiResponse.success(fieldIncidentService.getResolutionsByIncidentId(incidentId));
    }

    @GetMapping("/drivers/{driverId}/demerits")
    @Operation(summary = "Get demerit records by driver ID (UC18)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<DemeritRecord>> getDemerits(
            @PathVariable UUID driverId, @AuthenticationPrincipal ServiceActor caller) {
        access.requireOwner(driverId, null, caller.username(), caller.scope());
        return ApiResponse.success(fieldIncidentService.getDemeritsByDriverId(driverId));
    }

    @GetMapping("/drivers/{driverId}/demerit-summary")
    @Operation(summary = "Get driver cumulative demerit summary and governance status (UC18, BRULE-18)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<DriverDemeritSummaryResponse> getDriverDemeritSummary(
            @PathVariable UUID driverId, @AuthenticationPrincipal ServiceActor caller) {
        access.requireOwner(driverId, null, caller.username(), caller.scope());
        return ApiResponse.success(fieldIncidentService.getDriverDemeritSummary(driverId));
    }

    @PutMapping("/demerits/{demeritId}/review")
    @Operation(summary = "HR / Fleet Manager reviews demerit record for disciplinary decision (UC18, BRULE-18)")
    @PreAuthorize(ServicePermissions.SAFETY)
    public ApiResponse<DemeritRecord> reviewDemerit(
            @PathVariable UUID demeritId,
            @Valid @RequestBody DemeritReviewRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.username(), caller.scope());
        request.setReviewedBy(caller.username());
        return ApiResponse.success(
                "Cập nhật quyết định hội đồng kỷ luật thành công",
                fieldIncidentService.reviewDemeritRecord(demeritId, request));
    }
}
