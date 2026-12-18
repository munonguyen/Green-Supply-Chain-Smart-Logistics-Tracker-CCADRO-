package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MaintenanceRepositoryCustomImpl implements MaintenanceRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<String> findVehicleMaintenance(UUID maintenanceId) {
        return jdbc.queryForList("SELECT vehicle_id FROM vehicle_maintenance WHERE id=?", String.class, maintenanceId);
    }

    @Override
    public Integer countVehicleMaintenance(UUID id) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM vehicle_maintenance WHERE vehicle_id=? AND status='IN_PROGRESS'",
                Integer.class,
                id);
    }

    @Override
    public List<Map<String, Object>> findTrip(UUID id) {
        return jdbc.queryForList(
                "SELECT status FROM trip WHERE vehicle_id=? AND status IN"
                        + " ('SCHEDULED','EN_ROUTE','DELIVERED','DELAYED','IN_TRANSIT')",
                id);
    }
}
