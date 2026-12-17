package com.ccadro.routing.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class RouteSelectionLockRepositoryCustomImpl implements RouteSelectionLockRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> lockShipment(UUID id) {
        return jdbc.queryForList("SELECT status FROM shipment WHERE id=? AND NOT is_deleted FOR UPDATE", id);
    }

    @Override
    public Integer countDispatchOrder(UUID id) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM dispatch_order WHERE shipment_id=? AND status IN" + " ('PROCESSING','ASSIGNED')",
                Integer.class,
                id);
    }
}
