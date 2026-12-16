package com.ccadro.asset.fuel;

import static com.ccadro.asset.fuel.FuelAutomationDtos.*;
import static com.ccadro.asset.fuel.VehicleFuelDtos.*;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class VehicleFuelController {
    VehicleFuelService service;
    FuelStationAutomationService automation;

    @GetMapping("/vehicle-fuels")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<Catalog> overview(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.overview(caller.scope()));
    }

    @GetMapping("/vehicles/{id}/fuel-profile")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<VehicleFuelProfile> profile(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.profile(id, caller.scope()));
    }

    @PutMapping("/vehicles/{id}/fuel-profile")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<VehicleFuelProfile> save(
            @PathVariable UUID id, @RequestBody @Valid SaveProfile body, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.save(id, body, caller.username(), caller.scope()));
    }

    @PostMapping("/vehicles/{id}/fuel-assessment")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<Assessment> assess(
            @PathVariable UUID id, @RequestBody @Valid Scenario body, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.assess(id, body, caller.scope()));
    }

    @GetMapping("/fuel-stations")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<List<StationSummary>> stations(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(automation.listStations(caller.scope()));
    }

    @PostMapping("/fuel-stations")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<StationSummary> createStation(
            @RequestBody @Valid CreateStationRequest body, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(automation.createStation(body, caller.scope()));
    }

    @PostMapping("/fuel-stations/{stationCode}/authorize")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<AuthorizePumpDecision> authorizePump(
            @PathVariable String stationCode,
            @RequestBody @Valid AuthorizePumpRequest body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(automation.authorizePump(stationCode, body, caller.scope()));
    }

    @PostMapping("/fuel-stations/{stationCode}/transactions")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<List<TransactionRecord>> ingestTransactions(
            @PathVariable String stationCode,
            @RequestBody @Valid List<IngestTransactionRequest> body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(automation.ingestTransactions(stationCode, body, caller.username(), caller.scope()));
    }

    @GetMapping("/fuel-transactions")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<List<TransactionRecord>> listTransactions(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(automation.listTransactions(caller.scope()));
    }

    @GetMapping("/container-fuel-units")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<List<ContainerFuelSummary>> listContainerFuelUnits(
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(automation.listContainerFuelUnits(caller.scope()));
    }

    @PostMapping("/vehicle-fuels/batch-optimize")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<BatchOptimizeResponse> batchOptimize(
            @RequestBody @Valid BatchOptimizeRequest body, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(automation.batchOptimizeFleet(body, caller.scope()));
    }
}
