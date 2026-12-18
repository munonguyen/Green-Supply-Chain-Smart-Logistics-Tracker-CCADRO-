package com.ccadro.carbon.service;

import java.math.*;
import java.time.Instant;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.configuration.CcadroProperties;
import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.ccadro.carbon.entity.*;
import com.ccadro.carbon.mapper.CarbonMapper;
import com.ccadro.carbon.repository.*;
import com.ccadro.energy.FuelFactors;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * Planning is a distance estimate; completed diesel trips use explicitly declared whole-trip fuel.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmissionAccountingService {
    private final EmissionFactorRepository factors;
    private final EmissionCalculationRepository calculations;
    private final CarbonMapper mapper;
    private final CcadroProperties properties;
    private final TripCarbonAccess access;
    private final ObjectMapper json;

    public List<EmissionFactor> getAllFactors() {
        return factors.findAll();
    }

    public Optional<EmissionFactor> getFactorByCode(String code) {
        return factors.findByFactorCode(code);
    }

    public List<EmissionCalculation> getTripCalculations(UUID id) {
        return calculations.findByTripId(id);
    }

    public List<EmissionCalculationResponse> getTripCalculationResponses(UUID id) {
        return mapper.toResponseList(getTripCalculations(id));
    }

    @Transactional
    public EmissionCalculationResponse calculateGlecV3Emissions(
            EmissionCalculationRequest request, String actor, String scope) {
        access.lock(request.getTripId());
        var trip = access.context(request.getTripId(), actor, scope, true);
        String type = Objects.toString(request.getCalculationType(), "").strip().toUpperCase(Locale.ROOT);
        if ("POST_TRIP".equals(type)) type = "POST_TRIP_ACCOUNTING";
        require(Set.of("PLANNING", "POST_TRIP_ACCOUNTING").contains(type), "Loại tính toán không được hỗ trợ");
        var previous = calculations.findByTripId(request.getTripId());
        var result = new EmissionCalculation();
        result.setTripId(request.getTripId());
        result.setCalculationType(type);
        result.setVersionNumber(previous.stream()
                        .mapToInt(e -> e.getVersionNumber() == null ? 1 : e.getVersionNumber())
                        .max()
                        .orElse(0)
                + 1);
        result.setCalculatedAt(Instant.now());
        if ("POST_TRIP_ACCOUNTING".equals(type)) declaredFuel(request, trip, result);
        else {
            access.staff(scope);
            planning(request, result);
        }
        // A blocked accepted revision also invalidates the previous result for this calculation type.
        for (var old : previous)
            if (type.equals(old.getCalculationType()) && "CALCULATED".equals(old.getCalculationStatus()))
                old.setCalculationStatus("SUPERSEDED");
        calculations.saveAll(previous);
        return mapper.toResponse(calculations.saveAndFlush(result));
    }

    private void declaredFuel(EmissionCalculationRequest r, Map<String, Object> trip, EmissionCalculation out) {
        if (!"COMPLETED".equals(trip.get("status")))
            throw TripCarbonAccess.error(HttpStatus.CONFLICT, "Kết thúc cả chuyến trước khi khai nhiên liệu");
        BigDecimal km = decimal(trip.get("declared_distance_km")),
                empty = decimal(trip.get("empty_running_distance_km")),
                payload = decimal(trip.get("cargo_weight_tons"));
        require(
                km != null && km.signum() > 0 && empty != null && empty.signum() >= 0 && empty.compareTo(km) <= 0,
                "Chuyến thiếu km toàn chu kỳ/km rỗng đã khai");
        same(r.getTotalDistanceKm(), km, "Km không khớp số đã khai khi kết thúc chuyến");
        same(r.getEmptyRunningDistanceKm(), empty, "Km rỗng không khớp chuyến");
        same(r.getCargoPayloadTons(), payload, "Tải hàng không khớp vận đơn");
        String fuel = Objects.toString(trip.get("fuel_type"), "");
        require(
                r.getFuelType() == null || r.getFuelType().isBlank() || fuel.equalsIgnoreCase(r.getFuelType()),
                "Nhiên liệu không khớp xe được giao");
        require(
                r.getFuelConsumedLiters() != null && r.getFuelConsumedLiters().signum() > 0,
                "Nhập lít đã tiêu thụ, không dùng lượng dầu đã mua");
        require(
                r.getFuelEvidenceReference() != null
                        && r.getFuelEvidenceReference().strip().length() >= 10,
                "Ghi căn cứ lượng tiêu thụ cho toàn chu kỳ, gồm chạy rỗng và chờ");
        require(trip.get("end_time") instanceof java.sql.Timestamp, "Chuyến thiếu thời điểm kết thúc");
        out.setActivityEndedAt(((java.sql.Timestamp) trip.get("end_time")).toInstant());
        out.setCargoPayloadTons(payload);
        out.setTotalDistanceKm(km);
        out.setEmptyRunningDistanceKm(empty);
        out.setFuelConsumedLiters(r.getFuelConsumedLiters());
        out.setFuelEvidenceReference(r.getFuelEvidenceReference().strip());
        out.setCalculationMethod("FUEL_DECLARED");
        out.setDataQualityTier("DECLARED_INPUT");
        out.setAccountingBoundary("TTW_CO2");
        if (!"DIESEL".equalsIgnoreCase(fuel)) {
            blocked(out, "MVP chưa có hệ số CO₂ TTW phù hợp nhiên liệu xe này");
            return;
        }
        BigDecimal factor = new BigDecimal("10.21").divide(new BigDecimal("3.785411784"), 10, RoundingMode.HALF_UP);
        out.setFactorKgCo2PerLiter(factor);
        out.setFactorVersion(FuelFactors.VERSION);
        out.setFactorSource(FuelFactors.SOURCE);
        out.setTtwCo2Kg(r.getFuelConsumedLiters().multiply(factor).setScale(4, RoundingMode.HALF_UP));
        out.setCalculationStatus("CALCULATED");
        out.setDetailsJson(encode(Map.of(
                "label",
                "Ước tính CO₂ từ nhiên liệu khai báo",
                "fuelScope",
                "WHOLE_TRIP_INCLUDING_EMPTY_IDLE_AUXILIARY",
                "factorUnit",
                "kg CO2/L",
                "co2DirectlyMeasured",
                false,
                "countryBlendValidated",
                false,
                "certification",
                "NOT_ASSERTED")));
    }

    private void planning(EmissionCalculationRequest r, EmissionCalculation out) {
        require(
                r.getCargoPayloadTons() != null
                        && r.getCargoPayloadTons().signum() > 0
                        && r.getTotalDistanceKm() != null
                        && r.getTotalDistanceKm().signum() > 0,
                "Cần tải hàng và tổng km dương");
        BigDecimal empty = r.getEmptyRunningDistanceKm() == null ? BigDecimal.ZERO : r.getEmptyRunningDistanceKm();
        require(empty.signum() >= 0 && empty.compareTo(r.getTotalDistanceKm()) <= 0, "Km rỗng phải nằm trong tổng km");
        out.setCargoPayloadTons(r.getCargoPayloadTons());
        out.setTotalDistanceKm(r.getTotalDistanceKm());
        out.setEmptyRunningDistanceKm(empty);
        out.setCalculationMethod("DISTANCE_FACTOR_ESTIMATE");
        out.setDataQualityTier("TIER_2_MODELED");
        out.setAccountingBoundary("UNSPECIFIED");
        var optional = resolveEmissionFactor(r.getFuelType(), r.getEuroStandard());
        if (optional.isEmpty()) {
            blocked(out, "Thiếu hệ số duy nhất, hợp lệ cho nhiên liệu/Euro đã khai");
            return;
        }
        var f = optional.get();
        boolean daf = "GREAT_CIRCLE".equalsIgnoreCase(r.getDistanceSource());
        BigDecimal multiplier =
                daf ? BigDecimal.valueOf(properties.getCarbon().getDistanceAdjustmentFactor()) : BigDecimal.ONE;
        BigDecimal loadedKm = r.getTotalDistanceKm().subtract(empty).multiply(multiplier);
        BigDecimal tonneKm = r.getCargoPayloadTons().multiply(loadedKm);
        BigDecimal kg = tonneKm.multiply(f.getDefaultTonneKmFactor())
                .add(empty.multiply(multiplier).multiply(f.getEmptyFactorKgPerKm()))
                .setScale(4, RoundingMode.HALF_UP);
        out.setTotalDistanceKm(r.getTotalDistanceKm().multiply(multiplier));
        out.setEmptyRunningDistanceKm(empty.multiply(multiplier));
        out.setTotalCo2eKg(kg);
        out.setAccountingBoundary(f.getAccountingBoundary());
        if ("WTW".equals(f.getAccountingBoundary())) out.setWtwCo2eKg(kg);
        out.setFactorVersion(properties.getCarbon().getFactorVersion());
        out.setFactorSource(f.getSourceReference());
        out.setIsDafApplied(daf);
        out.setCalculationStatus("CALCULATED");
        out.setDetailsJson(encode(Map.of(
                "factorCode",
                f.getFactorCode(),
                "source",
                f.getSourceReference(),
                "tonneKm",
                tonneKm,
                "emptyKm",
                empty,
                "dafApplied",
                daf)));
    }

    public Optional<EmissionFactor> resolveEmissionFactor(String fuel, String euro) {
        if (fuel == null || fuel.isBlank() || euro == null || euro.isBlank()) return Optional.empty();
        var matches = factors.findAll().stream()
                .filter(EmissionFactor::isActive)
                .filter(f -> fuel.strip().equalsIgnoreCase(f.getFuelType())
                        && euro.strip().equalsIgnoreCase(f.getEuroStandard()))
                .filter(this::validFactor)
                .toList();
        return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
    }

    private boolean validFactor(EmissionFactor f) {
        return f.getDefaultTonneKmFactor() != null
                && f.getDefaultTonneKmFactor().signum() > 0
                && f.getEmptyFactorKgPerKm() != null
                && f.getEmptyFactorKgPerKm().signum() >= 0
                && f.getSourceReference() != null
                && !f.getSourceReference().isBlank();
    }

    private void blocked(EmissionCalculation out, String reason) {
        out.setCalculationStatus("BLOCKED");
        out.setBlockedReason(reason);
        out.setFactorVersion(null);
    }

    private static BigDecimal decimal(Object n) {
        return n == null ? null : new BigDecimal(n.toString());
    }

    private static void same(BigDecimal supplied, BigDecimal actual, String message) {
        require(supplied == null || supplied.compareTo(actual) == 0, message);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }

    private String encode(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Không lưu được nguồn tính", e);
        }
    }
}
