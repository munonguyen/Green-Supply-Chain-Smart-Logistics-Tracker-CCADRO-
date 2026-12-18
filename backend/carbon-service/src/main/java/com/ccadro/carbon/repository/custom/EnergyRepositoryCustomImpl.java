package com.ccadro.carbon.repository.custom;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.pagination.JdbcPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.fasterxml.jackson.databind.*;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class EnergyRepositoryCustomImpl implements EnergyRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public Long countVehicleEnergyProfile() {
        return jdbc.queryForObject(
                "SELECT COUNT(DISTINCT p.vehicle_id) FROM vehicle_energy_profile p JOIN vehicle v ON"
                        + " v.id=p.vehicle_id WHERE NOT v.is_deleted",
                Long.class);
    }

    @Override
    public Map<String, Object> countTripEnergyObservation() {
        return jdbc.queryForMap("SELECT COUNT(*) AS total,COUNT(CASE WHEN status='APPROVED' THEN 1 END) AS"
                + " approved,COUNT(CASE WHEN status='SUBMITTED' THEN 1 END) AS awaiting_review FROM"
                + " trip_energy_observation");
    }

    @Override
    public PageResult<Map<String, Object>> findTripEnergyObservation(Map<String, Object> parameters, PageInput input) {
        return JdbcPages.query(
                jdbc,
                """
SELECT p.*,v.vehicle_code,v.plate_number,checkup.report_json,
 EXISTS(SELECT 1 FROM trip_energy_observation corrected WHERE corrected.profile_id=p.id AND corrected.status='SUPERSEDED'
   AND(JSON_CONTAINS(checkup.report_json,JSON_QUOTE(corrected.id),'$.trainingIds')
   OR JSON_CONTAINS(checkup.report_json,JSON_QUOTE(corrected.id),'$.validationIds'))) AS validation_stale
FROM vehicle_energy_profile p JOIN vehicle v ON v.id=p.vehicle_id
LEFT JOIN energy_model_validation checkup ON checkup.id=(SELECT ev.id FROM energy_model_validation ev
  WHERE ev.profile_id=p.id ORDER BY ev.created_at DESC,ev.id DESC LIMIT 1)
WHERE NOT v.is_deleted AND p.revision=(SELECT MAX(n.revision) FROM vehicle_energy_profile n WHERE n.vehicle_id=p.vehicle_id)
""",
                "vehicle_code,id",
                parameters,
                input);
    }

    @Override
    public PageResult<Map<String, Object>> findTripEnergyObservationForObservations(
            Map<String, String> parameters, PageInput input) {
        return JdbcPages.query(
                jdbc,
                """
SELECT o.id,o.trip_id,t.trip_code,o.profile_id,p.vehicle_id,p.parameters_json,o.method,o.actual_main_liters,
 o.actual_auxiliary_liters,o.base_predicted_main_liters,o.payload_kg,o.idle_share,o.status,o.submitted_by,
 o.reviewed_by,o.measured_to,o.submitted_at,o.profile_frozen_before_trip,o.feature_quality
FROM trip_energy_observation o JOIN vehicle_energy_profile p ON p.id=o.profile_id JOIN trip t ON t.id=o.trip_id
WHERE (:trip='' OR o.trip_id=:trip)
""",
                "submitted_at DESC,id DESC",
                parameters,
                input);
    }

    @Override
    public List<Map<String, Object>> findVehicleEnergyProfile(UUID vehicleId) {
        return jdbc.queryForList(
                "SELECT revision FROM vehicle_energy_profile WHERE vehicle_id=? ORDER BY revision DESC" + " LIMIT 1",
                vehicleId);
    }

    @Override
    public int insertVehicleEnergyProfile(
            UUID id,
            UUID vehicleId,
            long revision,
            String key,
            String parameters,
            String evidenceReference,
            String actor) {
        return jdbc.update(
                "INSERT INTO"
                        + " vehicle_energy_profile(id,vehicle_id,revision,model_key,parameters_json,evidence_reference,created_by)"
                        + " VALUES(?,?,?,?,CAST(? AS JSON),?,?)",
                id,
                vehicleId,
                revision,
                key,
                parameters,
                evidenceReference,
                actor);
    }

    @Override
    public List<Map<String, Object>> lockTrip(UUID tripId) {
        return jdbc.queryForList("SELECT * FROM trip WHERE id=? AND NOT is_deleted FOR UPDATE", tripId);
    }

    @Override
    public Integer countDriver(Object id, String actor) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM driver WHERE id=? AND account_username=? AND NOT is_deleted",
                Integer.class,
                id,
                actor);
    }

    @Override
    public int insertTripEnergyObservation(
            UUID id,
            UUID tripId,
            UUID profileId,
            Instant measuredFrom,
            Instant measuredTo,
            String method,
            double actual,
            Double auxiliary,
            double mainEngineLiters,
            double payload,
            double idleShare,
            boolean profileFrozenBeforeTrip,
            String featureQuality,
            String conditionsJson,
            String measurementJson,
            String evidenceReference,
            String actor) {
        return jdbc.update(
                """
INSERT INTO trip_energy_observation(id,trip_id,profile_id,measured_from,measured_to,method,actual_main_liters,
 actual_auxiliary_liters,base_predicted_main_liters,payload_kg,idle_share,profile_frozen_before_trip,feature_quality,conditions_json,measurement_json,evidence_reference,submitted_by)
VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,CAST(? AS JSON),CAST(? AS JSON),?,?)
""",
                id,
                tripId,
                profileId,
                measuredFrom,
                measuredTo,
                method,
                actual,
                auxiliary,
                mainEngineLiters,
                payload,
                idleShare,
                profileFrozenBeforeTrip,
                featureQuality,
                conditionsJson,
                measurementJson,
                evidenceReference,
                actor);
    }

    @Override
    public List<Map<String, Object>> lockTripEnergyObservation(UUID id) {
        return jdbc.queryForList("SELECT * FROM trip_energy_observation WHERE id=? FOR UPDATE", id);
    }

    @Override
    public List<Map<String, Object>> lockTripForReview(Object id) {
        return jdbc.queryForList("SELECT id FROM trip WHERE id=? FOR UPDATE", id);
    }

    @Override
    public int updateTripEnergyObservation(Object tripId) {
        return jdbc.update(
                "UPDATE trip_energy_observation SET status='SUPERSEDED' WHERE trip_id=? AND" + " status='APPROVED'",
                tripId);
    }

    @Override
    public int updateTripEnergyObservationForReview(Object status, String actor, String evidenceReference, UUID id) {
        return jdbc.update(
                "UPDATE trip_energy_observation SET"
                        + " status=?,reviewed_by=?,review_reference=?,reviewed_at=NOW(6) WHERE id=?",
                status,
                actor,
                evidenceReference,
                id);
    }

    @Override
    public List<Map<String, Object>> findTripEnergyObservationForValidate(UUID profileId) {
        return jdbc.queryForList(
                "SELECT"
                        + " id,measured_to,base_predicted_main_liters,actual_main_liters,payload_kg,idle_share"
                        + " FROM trip_energy_observation WHERE profile_id=? AND status='APPROVED' AND"
                        + " profile_frozen_before_trip=true AND"
                        + " feature_quality='READY_FOR_RETROSPECTIVE_VALIDATION' AND"
                        + " base_predicted_main_liters>0 ORDER BY measured_to,id",
                profileId);
    }

    @Override
    public List<Map<String, Object>> findEnergyModelValidation(UUID profileId, String hash) {
        return jdbc.queryForList(
                "SELECT id,report_json FROM energy_model_validation WHERE profile_id=? AND" + " dataset_hash=?",
                profileId,
                hash);
    }

    @Override
    public int insertEnergyModelValidation(
            UUID id, UUID profileId, String hash, String status, String reportJson, String actor) {
        return jdbc.update(
                "INSERT INTO"
                        + " energy_model_validation(id,profile_id,dataset_hash,status,report_json,created_by)"
                        + " VALUES(?,?,?,?,CAST(? AS JSON),?)",
                id,
                profileId,
                hash,
                status,
                reportJson,
                actor);
    }

    @Override
    public List<Map<String, Object>> findTripEnergyObservationForObservation(UUID id) {
        return jdbc.queryForList("SELECT * FROM trip_energy_observation WHERE id=?", id);
    }

    @Override
    public List<Map<String, Object>> findTripEnergyObservationForValidation(String id) {
        return jdbc.queryForList(
                """
SELECT v.report_json,EXISTS(SELECT 1 FROM trip_energy_observation corrected
 WHERE corrected.profile_id=v.profile_id AND corrected.status='SUPERSEDED'
 AND(JSON_CONTAINS(v.report_json,JSON_QUOTE(corrected.id),'$.trainingIds') OR JSON_CONTAINS(v.report_json,JSON_QUOTE(corrected.id),'$.validationIds'))) AS stale
 FROM energy_model_validation v WHERE v.profile_id=? ORDER BY v.created_at DESC,v.id DESC LIMIT 1
""",
                id);
    }

    @Override
    public List<Map<String, Object>> findVehicleEnergyProfileForProfile(UUID id) {
        return jdbc.queryForList("SELECT * FROM vehicle_energy_profile WHERE id=?", id);
    }

    @Override
    public List<Map<String, Object>> lockVehicle(UUID id, boolean lock) {
        return jdbc.queryForList(
                "SELECT * FROM vehicle WHERE id=? AND NOT is_deleted" + (lock ? " FOR UPDATE" : ""), id);
    }

    @Override
    public List<Map<String, Object>> findShipment(Object shipment) {
        return jdbc.queryForList("SELECT cargo_weight_tons FROM shipment WHERE id=? AND NOT is_deleted", shipment);
    }

    @Override
    public int insertEnergyAuditEvent(UUID randomUUID, UUID ref, String action, String actor, Object traceId) {
        return jdbc.update(
                "INSERT INTO energy_audit_event(id,reference_id,action,actor,trace_id) VALUES(?,?,?,?,?)",
                randomUUID,
                ref,
                action,
                actor,
                traceId);
    }
}
