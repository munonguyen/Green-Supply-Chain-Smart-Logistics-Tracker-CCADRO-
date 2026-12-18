package com.ccadro.notification.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.notification.entity.EmergencyNotification;

@Repository
public interface EmergencyNotificationRepository extends JpaRepository<EmergencyNotification, UUID> {

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            value = "INSERT IGNORE INTO notification_event_inbox(event_id) VALUES(:id)",
            nativeQuery = true)
    int claimEvent(@org.springframework.data.repository.query.Param("id") String id);

    Optional<EmergencyNotification> findByEventId(UUID eventId);

    List<EmergencyNotification> findAllByOrderByCreatedAtDesc();

    List<EmergencyNotification> findByStatusOrderByCreatedAtDesc(String status);

    List<EmergencyNotification> findByTargetRoleOrderByCreatedAtDesc(String targetRole);

    List<EmergencyNotification> findByBroadcastTypeOrderByCreatedAtDesc(String broadcastType);

    List<EmergencyNotification> findByTargetAudienceOrderByCreatedAtDesc(String targetAudience);

    List<EmergencyNotification> findByTripIdOrderByCreatedAtDesc(UUID tripId);

    long countByStatus(String status);

    Optional<EmergencyNotification> findFirstByEventTypeAndTripIdAndSeverityAndCreatedAtAfterOrderByCreatedAtDesc(
            String eventType, UUID tripId, String severity, Instant createdAfter);
}
