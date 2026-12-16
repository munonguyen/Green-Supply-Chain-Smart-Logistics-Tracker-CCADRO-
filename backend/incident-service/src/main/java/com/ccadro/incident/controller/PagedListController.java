package com.ccadro.incident.controller;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.incident.dto.response.FieldIncidentResponse;
import com.ccadro.incident.service.IncidentListQueryService;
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
    IncidentListQueryService application;

    @GetMapping("/incidents/page")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageEnvelope<PageResult<FieldIncidentResponse>> incidents(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) UUID tripId,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.incidents(input, status, severity, tripId, caller));
    }
}
