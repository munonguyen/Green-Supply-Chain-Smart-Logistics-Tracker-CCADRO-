package com.ccadro.shipment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.shipment.entity.SagaStateLog;

@Repository
public interface SagaStateLogRepository extends JpaRepository<SagaStateLog, UUID> {
    List<SagaStateLog> findByShipmentIdOrderByCreatedAtDesc(UUID shipmentId);

    Optional<SagaStateLog> findFirstByShipmentIdOrderByCreatedAtDesc(UUID shipmentId);
}
