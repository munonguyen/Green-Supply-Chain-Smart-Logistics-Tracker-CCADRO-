package com.ccadro.shipment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class DispatchRecoveryRepositoryCustomImpl implements DispatchRecoveryRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<String> findDispatchOrder(String code) {
        return jdbc.queryForList("SELECT shipment_id FROM dispatch_order WHERE dispatch_code=?", String.class, code);
    }

    @Override
    public Integer countTrip(UUID shipmentId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM trip WHERE shipment_id=? AND is_deleted", Integer.class, shipmentId);
    }

    @Override
    public List<Map<String, Object>> findTrip(UUID shipmentId) {
        return jdbc.queryForList(
                "SELECT id,vehicle_id,driver_id,active_route_version_id,status FROM trip WHERE" + " shipment_id=?",
                shipmentId);
    }

    @Override
    public int insertDispatchRecoveryAudit(
            String id, String sagaId, String code, String actor, String reason, Object observedTripId) {
        return jdbc.update(
                "INSERT INTO"
                        + " dispatch_recovery_audit(id,saga_id,dispatch_code,actor,reason,observed_trip_id)"
                        + " VALUES(?,?,?,?,?,?)",
                id,
                sagaId,
                code,
                actor,
                reason,
                observedTripId);
    }
}
