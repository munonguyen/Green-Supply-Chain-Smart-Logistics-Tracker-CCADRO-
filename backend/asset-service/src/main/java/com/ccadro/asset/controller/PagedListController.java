package com.ccadro.asset.controller;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.response.*;
import com.ccadro.asset.entity.*;
import com.ccadro.asset.mapper.*;
import com.ccadro.asset.service.AssetListQueryService;
import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PagedListController {
    AssetListQueryService application;

    @GetMapping("/assets/vehicles/page")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageEnvelope<PageResult<VehicleResponse>> vehicles(
            @ModelAttribute PageInput input, @RequestParam(required = false) String status) {
        return PageEnvelope.of(application.vehicles(input, status));
    }

    @GetMapping("/assets/drivers/page")
    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public PageEnvelope<PageResult<DriverResponse>> drivers(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String licenseClass) {
        return PageEnvelope.of(application.drivers(input, status, licenseClass));
    }

    @GetMapping("/assets/containers/page")
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public PageEnvelope<PageResult<ContainerResponse>> containers(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID driverId,
            @RequestParam Map<String, String> filters,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.containers(input, status, driverId, filters, caller));
    }

    @GetMapping("/assets/containers/summary")
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public PageEnvelope<Map<String, Object>> containerSummary(@AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.containerSummary(caller));
    }

    @GetMapping("/assets/customer/containers")
    @PreAuthorize(ServicePermissions.CUSTOMER)
    public PageEnvelope<List<ContainerResponse>> ownContainers(
            @RequestParam List<UUID> shipmentIds, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.ownContainers(shipmentIds, caller));
    }

    @GetMapping("/assets/customer/drivers/page")
    @PreAuthorize(ServicePermissions.CUSTOMER)
    public PageEnvelope<PageResult<Map<String, Object>>> ownDrivers(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String licenseClass,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.ownDrivers(input, status, licenseClass, caller));
    }
}
