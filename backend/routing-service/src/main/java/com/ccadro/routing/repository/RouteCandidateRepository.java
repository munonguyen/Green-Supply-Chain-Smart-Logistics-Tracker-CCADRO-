package com.ccadro.routing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.routing.entity.RouteCandidate;

@Repository
public interface RouteCandidateRepository extends JpaRepository<RouteCandidate, UUID> {
    List<RouteCandidate> findByShipmentId(UUID shipmentId);
}
