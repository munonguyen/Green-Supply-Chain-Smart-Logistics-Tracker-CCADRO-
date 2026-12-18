package com.ccadro.carbon.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class TripCarbonAccessRepositoryCustomImpl implements TripCarbonAccessRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findTrip(UUID id) {
        return jdbc.queryForList(
                """
SELECT t.*,s.customer_id,s.cargo_weight_tons,v.fuel_type,v.euro_standard,d.account_username
FROM trip t JOIN shipment s ON s.id=t.shipment_id
JOIN vehicle v ON v.id=t.vehicle_id JOIN driver d ON d.id=t.driver_id
WHERE t.id=? AND NOT t.is_deleted AND NOT s.is_deleted
""",
                id);
    }

    @Override
    public Integer countUsers(String actor, Object customerId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username=? AND customer_id=? AND NOT is_deleted",
                Integer.class,
                actor,
                customerId);
    }

    @Override
    public List<Map<String, Object>> findTripForCustomerTrips(String actor) {
        return jdbc.queryForList(
                "SELECT t.id FROM trip t JOIN shipment s ON s.id=t.shipment_id JOIN users u ON"
                        + " u.customer_id=s.customer_id WHERE u.username=? AND NOT u.is_deleted AND NOT"
                        + " t.is_deleted AND NOT s.is_deleted",
                actor);
    }

    @Override
    public List<Map<String, Object>> lockTrip(UUID id) {
        return jdbc.queryForList("SELECT id FROM trip WHERE id=? AND NOT is_deleted FOR UPDATE", id);
    }
}
