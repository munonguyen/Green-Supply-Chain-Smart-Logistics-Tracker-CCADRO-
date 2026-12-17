package com.ccadro.identity.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.identity.entity.HubAuthAuditLog;

@Repository
public interface HubAuthAuditLogRepository extends JpaRepository<HubAuthAuditLog, UUID> {
    List<HubAuthAuditLog> findTop50ByOrderByCreatedAtDesc();

    List<HubAuthAuditLog> findTop50ByHubCodeOrderByCreatedAtDesc(String hubCode);
}
