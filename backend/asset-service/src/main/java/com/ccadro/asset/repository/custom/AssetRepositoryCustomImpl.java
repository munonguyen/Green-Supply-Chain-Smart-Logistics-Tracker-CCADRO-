package com.ccadro.asset.repository.custom;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class AssetRepositoryCustomImpl implements AssetRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public Boolean existsContainer(String containerCode, UUID driverId) {
        return jdbc.queryForObject(
                """
SELECT EXISTS(SELECT 1 FROM container c JOIN trip t ON t.shipment_id=c.assigned_shipment_id
  AND t.vehicle_id=c.assigned_vehicle_id AND t.driver_id=c.assigned_driver_id
  WHERE c.container_code=? AND c.assigned_driver_id=? AND NOT c.is_deleted
    AND NOT t.is_deleted AND t.status='EN_ROUTE')
""",
                Boolean.class,
                containerCode,
                driverId);
    }

    @Override
    public Boolean existsDispatchOrder(UUID driverId, UUID shipmentId, UUID vehicleId) {
        return jdbc.queryForObject(
                """
SELECT EXISTS (SELECT 1 FROM dispatch_order WHERE driver_id = ? AND shipment_id = ?
    AND vehicle_id = ? AND status = 'ASSIGNED')
""",
                Boolean.class,
                driverId,
                shipmentId,
                vehicleId);
    }
}
