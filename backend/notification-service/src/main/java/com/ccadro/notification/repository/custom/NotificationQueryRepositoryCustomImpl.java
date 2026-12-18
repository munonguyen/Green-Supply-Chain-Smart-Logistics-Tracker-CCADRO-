package com.ccadro.notification.repository.custom;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import com.ccadro.notification.entity.EmergencyNotification;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class NotificationQueryRepositoryCustomImpl implements NotificationQueryRepositoryCustom {
    private final EntityManager em;

    @Override
    public PageResult<EmergencyNotification> findNotifications(
            PageInput input, String status, String targetRole, UUID tripId) {
        return JpaPages.query(
                em,
                EmergencyNotification.class,
                input,
                filters("status", status, "targetRole", targetRole, "tripId", tripId),
                "createdAt",
                false);
    }
}
