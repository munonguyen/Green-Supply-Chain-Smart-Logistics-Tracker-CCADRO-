package com.ccadro.carbon.energy;

import java.util.*;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.carbon.dto.ApiResponse;
import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/carbon/energy")
@PreAuthorize(ServicePermissions.ADMIN)
@lombok.RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EnergyController {
    EnergyService service;

    @GetMapping
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<Map<String, Object>> overview(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.overview(caller.scope()));
    }

    @GetMapping("/observations/page")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public PageEnvelope<PageResult<Map<String, Object>>> observations(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) UUID tripId,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(service.observations(caller.scope(), input, tripId));
    }

    @GetMapping("/profiles/page")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public PageEnvelope<PageResult<Map<String, Object>>> profiles(
            @ModelAttribute PageInput input, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(service.profiles(caller.scope(), input));
    }

    @GetMapping("/observations/{id}")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<Map<String, Object>> observation(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.observationView(id, caller.scope()));
    }

    @PostMapping("/profiles/{vehicleId}")
    @PreAuthorize(ServicePermissions.CARBON_AUDIT)
    public ApiResponse<Map<String, Object>> profile(
            @PathVariable UUID vehicleId,
            @Valid @RequestBody EnergyDtos.SaveProfile request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.saveProfile(vehicleId, request, caller.username(), caller.scope()));
    }

    @PostMapping("/estimate")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public ApiResponse<Map<String, Object>> estimate(
            @Valid @RequestBody EnergyDtos.Estimate request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.estimate(request, caller.scope()));
    }

    @PostMapping("/observations")
    @PreAuthorize(ServicePermissions.DRIVER_OPERATIONS)
    public ApiResponse<Map<String, Object>> observe(
            @Valid @RequestBody EnergyDtos.Observation request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.observe(request, caller.username(), caller.scope()));
    }

    @PostMapping("/observations/{id}/review")
    @PreAuthorize(ServicePermissions.CARBON_AUDIT)
    public ApiResponse<Map<String, Object>> review(
            @PathVariable UUID id,
            @Valid @RequestBody EnergyDtos.Review request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.review(id, request, caller.username(), caller.scope()));
    }

    @PostMapping("/profiles/{id}/validate")
    @PreAuthorize(ServicePermissions.CARBON_AUDIT)
    public ApiResponse<Map<String, Object>> validate(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.validate(id, caller.username(), caller.scope()));
    }
}
