package com.ccadro.shipment.repository.custom;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.database.utils.SqlValues;
import com.ccadro.shipment.repository.projection.PinnedContainer;
import com.ccadro.shipment.repository.projection.VehicleCapacity;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class DispatchReservationRepositoryCustomImpl implements DispatchReservationRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public UUID findShipment(UUID shipmentId) {
        return jdbc.queryForObject("SELECT container_id FROM shipment WHERE id = ?", UUID.class, shipmentId);
    }

    @Override
    public List<PinnedContainer> lockContainer(UUID shipmentId, UUID containerId, UUID vehicleId, UUID driverId) {
        return jdbc.query(
                """
                SELECT assigned_vehicle_id, assigned_driver_id, assigned_shipment_id, id FROM container
                 WHERE NOT is_deleted AND status = 'ASSIGNED'
                   AND (assigned_shipment_id = ? OR id = ?)
                   FOR UPDATE
                """,
                (row, index) -> new PinnedContainer(
                        SqlValues.uuid(row, 4),
                        vehicleId.equals(SqlValues.uuid(row, 1))
                                && driverId.equals(SqlValues.uuid(row, 2))
                                && shipmentId.equals(SqlValues.uuid(row, 3))),
                shipmentId,
                containerId);
    }

    @Override
    public List<VehicleCapacity> lockVehicle(UUID vehicleId) {
        return jdbc.query(
                """
                SELECT status, max_payload_tons FROM vehicle WHERE id = ? AND NOT is_deleted FOR UPDATE
                """,
                (row, index) -> new VehicleCapacity(row.getString(1), row.getBigDecimal(2)),
                vehicleId);
    }

    @Override
    public List<String> lockDriver(UUID driverId) {
        return jdbc.query(
                """
                SELECT status FROM driver WHERE id = ? AND NOT is_deleted FOR UPDATE
                """,
                (row, index) -> row.getString(1),
                driverId);
    }

    @Override
    public List<String> findDriverDispatchQualification(UUID driverId) {
        return jdbc.query(
                """
                SELECT qualification_issue FROM driver_dispatch_qualification WHERE driver_id = ?
                """,
                (row, index) -> row.getString(1),
                driverId);
    }

    @Override
    public int updateVehicle(UUID vehicleId) {
        return jdbc.update("UPDATE vehicle SET status = 'ASSIGNED', updated_at = now() WHERE id = ?", vehicleId);
    }

    @Override
    public int updateDriver(UUID driverId) {
        return jdbc.update("UPDATE driver SET status = 'ASSIGNED', updated_at = now() WHERE id = ?", driverId);
    }
}
