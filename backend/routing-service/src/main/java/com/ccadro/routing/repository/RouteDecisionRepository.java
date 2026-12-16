package com.ccadro.routing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.routing.entity.RouteDecision;

@Repository
public interface RouteDecisionRepository extends JpaRepository<RouteDecision, UUID> {
    List<RouteDecision> findByShipmentId(UUID shipmentId);
}
