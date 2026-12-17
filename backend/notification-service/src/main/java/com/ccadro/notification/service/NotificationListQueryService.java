package com.ccadro.notification.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.notification.dto.response.EmergencyNotificationResponse;
import com.ccadro.notification.mapper.EmergencyNotificationMapper;
import com.ccadro.notification.repository.custom.NotificationQueryRepositoryCustom;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class NotificationListQueryService {
    private final NotificationQueryRepositoryCustom queries;

    private final EmergencyNotificationMapper notifications;

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageResult<EmergencyNotificationResponse> notifications(
            PageInput input, String status, String targetRole, UUID tripId) {
        return queries.findNotifications(input, filters("status", status, "targetRole", targetRole, "tripId", tripId))
                .map(notifications::toResponse);
    }
}
