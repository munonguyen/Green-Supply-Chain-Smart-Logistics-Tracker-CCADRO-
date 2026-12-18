package com.ccadro.carbon.repository.custom;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.fasterxml.jackson.databind.*;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface EnergyRepositoryCustom {
    Long countVehicleEnergyProfile();

    Map<String, Object> countTripEnergyObservation();

    PageResult<Map<String, Object>> findTripEnergyObservation(Map<String, Object> parameters, PageInput input);

    PageResult<Map<String, Object>> findTripEnergyObservationForObservations(
            Map<String, String> parameters, PageInput input);

    List<Map<String, Object>> findVehicleEnergyProfile(UUID vehicleId);

    int insertVehicleEnergyProfile(
            UUID id,
            UUID vehicleId,
            long revision,
            String key,
            String parameters,
            String evidenceReference,
            String actor);

    List<Map<String, Object>> lockTrip(UUID tripId);

    Integer countDriver(Object id, String actor);

    int insertTripEnergyObservation(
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
            String actor);

    List<Map<String, Object>> lockTripEnergyObservation(UUID id);

    List<Map<String, Object>> lockTripForReview(Object id);

    int updateTripEnergyObservation(Object tripId);

    int updateTripEnergyObservationForReview(Object status, String actor, String evidenceReference, UUID id);

    List<Map<String, Object>> findTripEnergyObservationForValidate(UUID profileId);

    List<Map<String, Object>> findEnergyModelValidation(UUID profileId, String hash);

    int insertEnergyModelValidation(
            UUID id, UUID profileId, String hash, String status, String reportJson, String actor);

    List<Map<String, Object>> findTripEnergyObservationForObservation(UUID id);

    List<Map<String, Object>> findTripEnergyObservationForValidation(String id);

    List<Map<String, Object>> findVehicleEnergyProfileForProfile(UUID id);

    List<Map<String, Object>> lockVehicle(UUID id, boolean lock);

    List<Map<String, Object>> findShipment(Object shipment);

    int insertEnergyAuditEvent(UUID randomUUID, UUID ref, String action, String actor, Object traceId);
}
