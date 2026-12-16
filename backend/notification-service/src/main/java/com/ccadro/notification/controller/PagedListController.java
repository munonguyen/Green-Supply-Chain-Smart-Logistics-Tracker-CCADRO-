package com.ccadro.notification.controller;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.notification.dto.response.EmergencyNotificationResponse;
import com.ccadro.notification.service.NotificationListQueryService;
import com.ccadro.pagination.*;
import com.ccadro.security.ServicePermissions;

import lombok.RequiredArgsConstructor;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
public class PagedListController {
    private final NotificationListQueryService application;

    @GetMapping("/notifications/page")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageEnvelope<PageResult<EmergencyNotificationResponse>> notifications(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String targetRole,
            @RequestParam(required = false) UUID tripId) {
        return PageEnvelope.of(application.notifications(input, status, targetRole, tripId));
    }
}
