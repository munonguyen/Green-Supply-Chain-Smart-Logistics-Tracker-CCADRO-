package com.ccadro.notification.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.*;

import jakarta.persistence.EntityManager;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.notification.dto.response.EmergencyNotificationResponse;
import com.ccadro.notification.entity.EmergencyNotification;
import com.ccadro.notification.mapper.EmergencyNotificationMapper;
import com.ccadro.pagination.*;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class NotificationListQueryService {
    private final EntityManager em;
    private final EmergencyNotificationMapper notifications;

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageResult<EmergencyNotificationResponse> notifications(
            PageInput input, String status, String targetRole, UUID tripId) {
        return JpaPages.query(
                        em,
                        EmergencyNotification.class,
                        input,
                        filters("status", status, "targetRole", targetRole, "tripId", tripId),
                        "createdAt",
                        false)
                .map(notifications::toResponse);
    }
}
