package com.ccadro.incident.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.incident.entity.ExceptionResolution;

@Repository
public interface ExceptionResolutionRepository extends JpaRepository<ExceptionResolution, UUID> {
    Optional<ExceptionResolution> findByIncidentId(UUID incidentId);
}
