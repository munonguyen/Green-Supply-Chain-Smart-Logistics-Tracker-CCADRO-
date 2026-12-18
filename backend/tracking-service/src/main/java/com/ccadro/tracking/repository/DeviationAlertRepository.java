package com.ccadro.tracking.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.tracking.entity.DeviationAlert;

@Repository
public interface DeviationAlertRepository extends JpaRepository<DeviationAlert, UUID> {
    List<DeviationAlert> findByTripId(UUID tripId);

    List<DeviationAlert> findByTripIdAndStatus(UUID tripId, String status);
}
