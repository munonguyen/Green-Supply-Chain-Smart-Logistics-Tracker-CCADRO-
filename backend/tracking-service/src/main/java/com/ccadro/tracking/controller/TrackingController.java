package com.ccadro.tracking.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.tracking.controller.dto.IngestTelemetryRequest;
import com.ccadro.tracking.dto.ApiResponse;
import com.ccadro.tracking.dto.request.CreateTripRequest;
import com.ccadro.tracking.dto.request.RerouteApprovalRequest;
import com.ccadro.tracking.dto.response.DeviationAlertResponse;
import com.ccadro.tracking.dto.response.LiveFleetTelemetryResponse;
import com.ccadro.tracking.dto.response.RerouteProposalResponse;
import com.ccadro.tracking.dto.response.TelemetryResponse;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.mapper.TrackingMapper;
import com.ccadro.tracking.service.DriverTripAccess;
import com.ccadro.tracking.service.TrackingApplicationService;
import com.ccadro.tracking.service.TrackingService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Trip Tracking & Dynamic Rerouting",
        description = "UC07, UC08, UC09, UC10 - Real-time GPS telemetry, 3-point deviation buffer state machine &"
                + " Human-in-the-Loop reroute approval (BRULE-08, BRULE-09, BRULE-10)")
@PreAuthorize(ServicePermissions.ADMIN)
public class TrackingController {
    private final TrackingApplicationService application;

    TrackingService trackingService;
    TrackingMapper trackingMapper;
    DriverTripAccess driverAccess;

    @PostMapping("/telemetry")
    @Operation(
            summary = "Ingest GPS Telemetry Point with Quality Gate, Deviation State Machine & Arrival Geofence"
                    + " (UC08, UC09, BRULE-10)")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.DRIVER)
    public ApiResponse<TelemetryResponse> ingestTelemetry(
            @Valid @RequestBody IngestTelemetryRequest request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Dữ liệu telemetry được ghi nhận thành công", application.ingestTelemetry(request, caller));
    }

    @PostMapping("/trips")
    @Operation(summary = "Create or initialize Trip from Dispatch Saga (UC06, UC07)")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.OPERATIONS)
    public ApiResponse<Trip> createTrip(@Valid @RequestBody CreateTripRequest request) {
        return ApiResponse.success("Khởi tạo chuyến xe theo dõi thành công", trackingService.createOrGetTrip(request));
    }

    @GetMapping("/trips")
    @Operation(summary = "List all trips with Elastic search (?q=), driverId and soft-delete filter (UC07)")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public ApiResponse<List<Trip>> getAllTrips(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @RequestParam(required = false) UUID driverId,
            @AuthenticationPrincipal ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope()))
            return ApiResponse.success(trackingService.getAllTrips(q, false, driverAccess.resolve(caller.username())));
        return ApiResponse.success(trackingService.getAllTrips(q, includeDeleted, driverId));
    }

    @DeleteMapping("/trips/{tripId}")
    @Operation(summary = "Soft delete trip")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public ApiResponse<Trip> softDeleteTrip(@PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã xóa mềm chuyến xe", trackingService.softDeleteTrip(tripId, caller.username()));
    }

    @PostMapping("/trips/{tripId}/restore")
    @Operation(summary = "Restore soft-deleted trip")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public ApiResponse<Trip> restoreTrip(@PathVariable UUID tripId) {
        return ApiResponse.success("Đã khôi phục chuyến xe", trackingService.restoreTrip(tripId));
    }

    @GetMapping("/fleet/live")
    @Operation(
            summary = "Get real-time fleet GPS telemetry snapshot aggregated from Trip, TelemetryEvent,"
                    + " RouteVersion & Container IoT (UC08)")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public ApiResponse<List<LiveFleetTelemetryResponse>> getLiveFleetTelemetry(
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID driverId,
            @AuthenticationPrincipal ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverId = driverAccess.resolve(caller.username());
        return ApiResponse.success(trackingService.getLiveFleetTelemetry(customerId, q, driverId));
    }

    @GetMapping("/trips/{tripId}/live")
    @Operation(summary = "Get real-time telemetry state, ETA, progress & deviation for a single Trip")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public ApiResponse<LiveFleetTelemetryResponse> getLiveTripTelemetry(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return ApiResponse.success(trackingService.getLiveTripTelemetry(tripId));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to Server-Sent Events (SSE) real-time fleet GPS stream")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public SseEmitter streamFleetTelemetry(@RequestParam(required = false) String customerId) {
        return trackingService.subscribeFleetStream(customerId);
    }

    @GetMapping("/trips/{tripId}")
    @Operation(summary = "Get trip tracking state (UC07, UC08)")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public ApiResponse<Trip> getTrip(@PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return ApiResponse.success(trackingService.getTripById(tripId));
    }

    @PutMapping("/trips/{tripId}/start")
    @Operation(summary = "Start trip execution (UC07)")
    @PreAuthorize(ServicePermissions.DRIVER)
    public ApiResponse<Trip> startTrip(@PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Chuyến xe đã bắt đầu lăn bánh (EN_ROUTE)",
                driverAccess.start(tripId, caller.username(), caller.scope()));
    }

    @PutMapping("/trips/{tripId}/complete")
    @Operation(summary = "Complete trip execution (UC07)")
    @PreAuthorize(ServicePermissions.DRIVER_OPERATIONS)
    public ApiResponse<Trip> completeTrip(
            @PathVariable UUID tripId,
            @Valid @RequestBody com.ccadro.tracking.dto.request.CompleteTripRequest data,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Chuyến xe đã hoàn thành hành trình (COMPLETED)", application.completeTrip(tripId, data, caller));
    }

    @GetMapping("/trips/{tripId}/telemetry")
    @Operation(summary = "Get historical GPS telemetry track for trip (UC08)")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public ApiResponse<List<TelemetryResponse>> getTelemetryHistory(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return ApiResponse.success(trackingService.getTelemetryHistory(tripId).stream()
                .map(trackingMapper::toTelemetryResponse)
                .toList());
    }

    @GetMapping("/trips/{tripId}/alerts")
    @Operation(summary = "Get deviation alerts for trip (UC09)")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public ApiResponse<List<DeviationAlertResponse>> getAlerts(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return ApiResponse.success(trackingMapper.toDeviationAlertResponseList(trackingService.getAlerts(tripId)));
    }

    @GetMapping("/trips/{tripId}/proposals")
    @Operation(summary = "Get dynamic reroute proposals for trip (UC10)")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public ApiResponse<List<RerouteProposalResponse>> getProposals(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        if (driverAccess.isDriver(caller.scope())) driverAccess.requireOwner(tripId, caller.username());
        return ApiResponse.success(trackingService.getProposalResponses(tripId));
    }

    @PutMapping("/reroute-proposals/{proposalId}/decision")
    @Operation(summary = "Dispatcher approves or rejects a reroute proposal - Human-in-the-Loop (UC10, BRULE-09)")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public ApiResponse<RerouteProposalResponse> decideRerouteProposal(
            @PathVariable UUID proposalId,
            @Valid @RequestBody RerouteApprovalRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã ghi nhận quyết định phê duyệt đổi tuyến của Điều hành viên",
                application.decideRerouteProposal(proposalId, request, caller));
    }

    @PostMapping("/trips/{tripId}/proposals/calculate")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public ApiResponse<RerouteProposalResponse> calculateRoadReroute(@PathVariable UUID tripId) {
        var proposal = trackingService.calculateRoadReroute(tripId);
        return ApiResponse.success(
                proposal.isPresent()
                        ? "Đã tính đề xuất từ đường thực"
                        : "Chưa có phương án đạt ngưỡng lợi ích hoặc chuyến chưa chạy",
                proposal.orElse(null));
    }
}
