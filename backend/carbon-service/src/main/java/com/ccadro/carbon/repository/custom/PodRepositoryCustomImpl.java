package com.ccadro.carbon.repository.custom;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PodRepositoryCustomImpl implements PodRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public Integer countContainer(UUID shipmentId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM container WHERE assigned_shipment_id=? AND NOT is_deleted AND"
                        + " status<>'DELIVERED'",
                Integer.class,
                shipmentId);
    }

    @Override
    public int updateTrip(UUID tripId) {
        return jdbc.update(
                "UPDATE trip SET"
                        + " status='DELIVERED',arrival_status='DELIVERED',arrived_at=NOW(6),updated_at=NOW(6)"
                        + " WHERE id=?",
                tripId);
    }

    @Override
    public int updateShipment(UUID shipmentId) {
        return jdbc.update("UPDATE shipment SET status='DELIVERED',updated_at=NOW(6) WHERE id=?", shipmentId);
    }
}
