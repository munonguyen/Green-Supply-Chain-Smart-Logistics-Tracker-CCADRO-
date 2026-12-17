package com.ccadro.tracking.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class TripRepositoryCustomImpl implements TripRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> lockTrip(UUID tripId) {
        return jdbc.queryForList("SELECT id FROM trip WHERE id=? AND NOT is_deleted FOR UPDATE", tripId);
    }

    @Override
    public List<Map<String, Object>> findProofOfDelivery(UUID tripId, UUID shipmentId) {
        return jdbc.queryForList(
                "SELECT actual_distance_km FROM proof_of_delivery WHERE trip_id=? AND shipment_id=?",
                tripId,
                shipmentId);
    }

    @Override
    public int updateShipment(UUID shipmentId) {
        return jdbc.update("UPDATE shipment SET status='COMPLETED',updated_at=NOW(6) WHERE id=?", shipmentId);
    }

    @Override
    public int updateDispatchOrder(UUID tripId) {
        return jdbc.update(
                "UPDATE dispatch_order SET status='COMPLETED' WHERE trip_id=? AND status='ASSIGNED'", tripId);
    }

    @Override
    public int updateVehicle(UUID vehicleId, UUID vehicleId2, UUID tripId) {
        return jdbc.update(
                "UPDATE vehicle SET status='AVAILABLE' WHERE id=? AND status IN ('ASSIGNED','IN_TRANSIT')"
                        + " AND NOT EXISTS (SELECT 1 FROM trip WHERE vehicle_id=? AND id<>? AND status IN"
                        + " ('SCHEDULED','EN_ROUTE','DELIVERED') AND NOT is_deleted)",
                vehicleId,
                vehicleId2,
                tripId);
    }

    @Override
    public int updateDriver(UUID driverId, UUID driverId2, UUID tripId) {
        return jdbc.update(
                "UPDATE driver SET status='AVAILABLE' WHERE id=? AND status IN ('ASSIGNED','ON_TRIP') AND"
                        + " NOT EXISTS (SELECT 1 FROM trip WHERE driver_id=? AND id<>? AND status IN"
                        + " ('SCHEDULED','EN_ROUTE','DELIVERED') AND NOT is_deleted)",
                driverId,
                driverId2,
                tripId);
    }
}
