package com.ccadro.shipment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class TripDispatchSagaOrchestratorRepositoryCustomImpl implements TripDispatchSagaOrchestratorRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findTrip(UUID trip) {
        return jdbc.queryForList(
                "SELECT shipment_id,vehicle_id,driver_id,active_route_version_id,status FROM trip WHERE"
                        + " id=? AND NOT is_deleted",
                trip);
    }
}
