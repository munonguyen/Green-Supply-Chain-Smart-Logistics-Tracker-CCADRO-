package com.ccadro.routing.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.databind.*;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class RouteEnergyProfilesRepositoryCustomImpl implements RouteEnergyProfilesRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findVehicleEnergyProfile(UUID vehicleId) {
        return jdbc.queryForList(
                """
SELECT p.*,v.fuel_type,v.euro_standard,v.empty_weight_tons,v.max_payload_tons FROM vehicle_energy_profile p JOIN vehicle v ON v.id=p.vehicle_id
WHERE p.vehicle_id=? AND NOT v.is_deleted ORDER BY p.revision DESC LIMIT 1
""",
                vehicleId);
    }

    @Override
    public List<Map<String, Object>> findTripEnergyObservation(Object profileId) {
        return jdbc.queryForList(
                """
SELECT v.report_json,EXISTS(SELECT 1 FROM trip_energy_observation corrected
 WHERE corrected.profile_id=v.profile_id AND corrected.status='SUPERSEDED'
 AND(JSON_CONTAINS(v.report_json,JSON_QUOTE(corrected.id),'$.trainingIds') OR JSON_CONTAINS(v.report_json,JSON_QUOTE(corrected.id),'$.validationIds'))) AS stale
 FROM energy_model_validation v WHERE v.profile_id=? ORDER BY v.created_at DESC,v.id DESC LIMIT 1
""",
                profileId);
    }
}
