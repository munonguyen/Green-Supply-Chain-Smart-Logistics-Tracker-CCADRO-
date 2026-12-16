package com.ccadro.tracking.controller;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.service.TrackingListQueryService;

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
    TrackingListQueryService application;

    @GetMapping("/tracking/trips/page")
    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public PageEnvelope<PageResult<Trip>> trips(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) UUID driverId,
            @RequestParam(required = false) UUID shipmentId,
            @RequestParam(required = false) List<UUID> shipmentIds,
            @RequestParam(required = false) String status,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.trips(input, driverId, shipmentId, shipmentIds, status, caller));
    }
}
