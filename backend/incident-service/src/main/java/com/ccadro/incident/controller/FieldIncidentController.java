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
import com.ccadro.incident.service.IncidentApplicationService;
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
    IncidentApplicationService application;

    @GetMapping
    @Operation(summary = "List all field incidents with Elastic search (?q=) and soft-delete filter")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<FieldIncidentResponse>> getAll(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getAll(q, includeDeleted, caller));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft delete field incident")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<FieldIncidentResponse> softDelete(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã xóa mềm báo cáo sự cố", application.softDelete(id, caller));
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Restore soft-deleted field incident")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<FieldIncidentResponse> restore(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã khôi phục báo cáo sự cố", application.restore(id, caller));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get field incident by ID")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<FieldIncidentResponse> getById(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getById(id, caller));
    }

    @GetMapping("/trips/{tripId}")
    @Operation(summary = "Get field incidents by trip ID")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<FieldIncidentResponse>> getByTripId(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getByTripId(tripId, caller));
    }

    @PostMapping
    @Operation(summary = "Report a new field incident (UC16, BRULE-17)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<FieldIncidentResponse> create(
            @Valid @RequestBody FieldIncidentCreateRequest request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Báo cáo sự cố hiện trường thành công", application.create(request, caller));
    }

    @PostMapping("/{incidentId}/resolve")
    @Operation(summary = "Supervisor resolves a field incident (UC17, BRULE-17)")
    @PreAuthorize(ServicePermissions.SAFETY)
    public ApiResponse<ExceptionResolution> resolveIncident(
            @PathVariable UUID incidentId,
            @Valid @RequestBody ExceptionResolutionRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Thẩm định và xử lý sự cố hiện trường thành công",
                application.resolveIncident(incidentId, request, caller));
    }

    @GetMapping("/{incidentId}/resolutions")
    @Operation(summary = "Get exception resolutions by incident ID (UC17)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<ExceptionResolution>> getResolutions(
            @PathVariable UUID incidentId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getResolutions(incidentId, caller));
    }

    @GetMapping("/drivers/{driverId}/demerits")
    @Operation(summary = "Get demerit records by driver ID (UC18)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<DemeritRecord>> getDemerits(
            @PathVariable UUID driverId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getDemerits(driverId, caller));
    }

    @GetMapping("/drivers/{driverId}/demerit-summary")
    @Operation(summary = "Get driver cumulative demerit summary and governance status (UC18, BRULE-18)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<DriverDemeritSummaryResponse> getDriverDemeritSummary(
            @PathVariable UUID driverId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getDriverDemeritSummary(driverId, caller));
    }

    @PutMapping("/demerits/{demeritId}/review")
    @Operation(summary = "HR / Fleet Manager reviews demerit record for disciplinary decision (UC18, BRULE-18)")
    @PreAuthorize(ServicePermissions.SAFETY)
    public ApiResponse<DemeritRecord> reviewDemerit(
            @PathVariable UUID demeritId,
            @Valid @RequestBody DemeritReviewRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Cập nhật quyết định hội đồng kỷ luật thành công",
                application.reviewDemerit(demeritId, request, caller));
    }
}
