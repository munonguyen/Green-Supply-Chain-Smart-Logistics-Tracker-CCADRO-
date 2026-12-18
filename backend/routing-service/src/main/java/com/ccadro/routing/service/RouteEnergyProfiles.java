package com.ccadro.routing.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ccadro.energy.EnergyModel;
import com.ccadro.energy.FuelFactors;
import com.ccadro.routing.entity.RouteCandidateData;
import com.ccadro.routing.entity.RouteRequest;
import com.ccadro.routing.exception.AppException;
import com.ccadro.routing.exception.ErrorCode;
import com.ccadro.routing.repository.custom.RouteEnergyProfilesRepositoryCustom;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RouteEnergyProfiles {
    private final RouteEnergyProfilesRepositoryCustom queries;

    private final ObjectMapper json;

    public void attach(RouteRequest request, UUID vehicleId, boolean required) {
        if (vehicleId == null) {
            if (required) throw invalid("Chọn xe và hồ sơ năng lượng trước khi tìm tuyến ít nhiên liệu");
            return;
        }
        var rows = queries.findVehicleEnergyProfile(vehicleId);
        if (rows.isEmpty()) {
            if (required)
                throw invalid("Xe chưa có hồ sơ năng lượng có căn cứ. Khai báo hồ sơ trước khi xếp hạng nhiên liệu");
            return;
        }
        var row = rows.get(0);
        try {
            var profile = json.readValue(row.get("parameters_json").toString(), EnergyModel.Profile.class);
            if (!profile.fuelType().equals(row.get("fuel_type")))
                throw invalid("Nhiên liệu xe đã thay đổi; cập nhật hồ sơ");
            double cargo = request.getCargoWeightTons().doubleValue() * 1000;
            if (cargo > ((Number) row.get("max_payload_tons")).doubleValue() * 1000
                    || profile.emptyMassKg() + cargo > profile.maxGrossMassKg())
                throw invalid("Tải trọng vận đơn vượt hồ sơ xe/tổ hợp cho phép");
            request.setVehicleFuelType(profile.fuelType());
            request.setEuroStandard(Objects.toString(row.get("euro_standard"), null));
            request.setVehicleId(vehicleId);
            request.setEnergyProfile(profile);
            request.setEnergyProfileId(row.get("id").toString());
            request.setEnergyModelKey(row.get("model_key").toString());
            var validations = queries.findTripEnergyObservation(row.get("id"));
            JsonNode report = validations.isEmpty()
                    ? json.createObjectNode().put("status", "NOT_VALIDATED")
                    : json.readTree(validations.get(0).get("report_json").toString());
            if (!validations.isEmpty()
                    && (Boolean.TRUE.equals(validations.get(0).get("stale"))
                            || validations.get(0).get("stale") instanceof Number n && n.intValue() == 1)) {
                ((ObjectNode) report).put("status", "STALE_LABEL_CORRECTION");
                ((ObjectNode) report).remove("correctionFactor");
            }
            // Missing future stop/grade/idle data prevents transferring retrospective calibration to this
            // route forecast.
            request.setEnergyCorrectionFactor(1.0);
            request.setEnergyValidationStatus(report.path("status").asText("NOT_VALIDATED"));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid persisted vehicle energy profile", e);
        }
    }

    public void estimate(RouteRequest request, List<RouteCandidateData> candidates) {
        if (request.getEnergyProfile() == null) return;
        for (var c : candidates) {
            try {
                var meta = c.getRoutingMetadataJson() == null
                        ? json.createObjectNode()
                        : (ObjectNode) json.readTree(c.getRoutingMetadataJson());
                if (!"TOMTOM".equals(c.getProviderName())) {
                    double seconds = c.getDurationSeconds().doubleValue(),
                            distance = c.getDistanceMeters().doubleValue();
                    var estimate = EnergyModel.estimate(
                            request.getEnergyProfile(),
                            request.getCargoWeightTons().doubleValue() * 1000,
                            List.of(new EnergyModel.Segment(distance, seconds, 0, 0, null, null, null, false, true)));
                    double corrected = estimate.mainEngineLiters()
                                    * Objects.requireNonNullElse(request.getEnergyCorrectionFactor(), 1.0)
                            + estimate.auxiliaryLiters();
                    c.setEstimatedFuelLiters(BigDecimal.valueOf(corrected));
                    meta.set("energyBreakdown", json.valueToTree(estimate));
                    meta.put("trafficEffect", "NOT_AVAILABLE; PROVIDER_DURATION_TREATED_AS_MOVING_TIME");
                    meta.put("localCorrectionApplied", false);
                    meta.put("fuelValidationStatus", request.getEnergyValidationStatus());
                } else meta.put("fuelValidationStatus", "TOMTOM_MODEL_NOT_VALIDATED_BY_LOCAL_HOLDOUT");
                meta.put("vehicleId", request.getVehicleId().toString());
                meta.put("energyProfileId", request.getEnergyProfileId());
                meta.put("energyModelKey", request.getEnergyModelKey());
                meta.put(
                        "fuelEstimateSource",
                        "TOMTOM".equals(c.getProviderName())
                                ? "TOMTOM_PROFILED_COMBUSTION"
                                : "LOCAL_PHYSICS_WITH_MISSING_TRAFFIC");
                meta.put("co2Boundary", "TTW_CO2");
                meta.put("coldStartIncludedInProvider", false);
                meta.put("factorVersion", FuelFactors.VERSION);
                meta.put("factorSource", FuelFactors.SOURCE);
                meta.put("estimatedFuelLiters", c.getEstimatedFuelLiters());
                meta.put("accuracy90To99Verified", false);
                meta.put("fuelOptimizationRequested", "MIN_FUEL".equals(request.getObjective()));
                c.setRoutingMetadataJson(json.writeValueAsString(meta));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, message);
    }
}
