package com.ccadro.routing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.routing.entity.RouteVersion;

@Repository
public interface RouteVersionRepository extends JpaRepository<RouteVersion, UUID> {
    List<RouteVersion> findByShipmentIdOrderByVersionNumberDesc(UUID shipmentId);

    Optional<RouteVersion> findByShipmentIdAndIsActiveTrue(UUID shipmentId);

    Optional<RouteVersion> findByShipmentIdAndReason(UUID shipmentId, String reason);
}
