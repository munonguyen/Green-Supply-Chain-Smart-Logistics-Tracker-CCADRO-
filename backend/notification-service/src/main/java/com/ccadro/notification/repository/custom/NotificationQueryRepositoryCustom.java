package com.ccadro.notification.repository.custom;

import java.util.UUID;

import com.ccadro.notification.entity.EmergencyNotification;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface NotificationQueryRepositoryCustom {
    PageResult<EmergencyNotification> findNotifications(PageInput input, String status, String targetRole, UUID tripId);
}
