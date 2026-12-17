package com.ccadro.incident.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class IncidentActorAccessRepositoryCustomImpl implements IncidentActorAccessRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findDriver(String actor) {
        return jdbc.queryForList(
                "SELECT id FROM driver WHERE lower(account_username)=lower(?) AND NOT is_deleted", actor);
    }

    @Override
    public Integer countTrip(UUID trip, String driverId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM trip WHERE id=? AND driver_id=? AND NOT is_deleted",
                Integer.class,
                trip,
                driverId);
    }
}
