package com.ccadro.tracking.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.tracking.entity.TelemetryEvent;

@Repository
public interface TelemetryEventRepository extends JpaRepository<TelemetryEvent, UUID> {
    Optional<TelemetryEvent> findByExternalEventId(UUID externalEventId);

    List<TelemetryEvent> findByTripIdOrderByTimestampAsc(UUID tripId);

    List<TelemetryEvent> findTop3ByTripIdAndQualityPassedTrueOrderByTimestampDesc(UUID tripId);

    Optional<TelemetryEvent> findFirstByTripIdAndQualityPassedTrueOrderByTimestampDesc(UUID tripId);
}
