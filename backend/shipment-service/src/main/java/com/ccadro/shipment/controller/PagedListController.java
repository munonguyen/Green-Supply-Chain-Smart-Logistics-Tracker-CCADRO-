package com.ccadro.shipment.controller;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.shipment.dto.response.ShipmentPageResponse;
import com.ccadro.shipment.service.ShipmentListQueryService;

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
    ShipmentListQueryService application;

    @GetMapping("/shipments/page")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public PageEnvelope<ShipmentPageResponse> shipments(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String after) {
        return application.shipments(input, status, customerId, after);
    }

    @GetMapping("/shipments/customer/{customerId}/page")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and #customerId.equalsIgnoreCase(principal.customerId()))")
    public PageEnvelope<ShipmentPageResponse> customer(
            @PathVariable String customerId,
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String containerType,
            @RequestParam(required = false) String after,
            @AuthenticationPrincipal ServiceActor caller) {
        return application.customer(customerId, input, status, containerType, after, caller);
    }

    @GetMapping("/shipments/summary")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public PageEnvelope<Map<String, Object>> summary() {
        return PageEnvelope.of(application.summary());
    }

    @GetMapping("/shipments/customer/{customerId}/summary")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and #customerId.equalsIgnoreCase(principal.customerId()))")
    public PageEnvelope<Map<String, Object>> ownSummary(
            @PathVariable String customerId, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.ownSummary(customerId, caller));
    }
}
