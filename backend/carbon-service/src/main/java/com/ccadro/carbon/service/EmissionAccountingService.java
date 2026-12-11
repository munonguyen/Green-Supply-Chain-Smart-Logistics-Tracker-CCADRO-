package com.ccadro.carbon.service;

import com.ccadro.carbon.configuration.CcadroProperties;
import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.ccadro.carbon.entity.EmissionCalculation;
import com.ccadro.carbon.entity.EmissionFactor;
import com.ccadro.carbon.mapper.CarbonMapper;
import com.ccadro.carbon.repository.EmissionCalculationRepository;
import com.ccadro.carbon.repository.EmissionFactorRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kế toán phát thải khí nhà kính chuẩn GLEC v3 / ISO 14083 (UC12): - Tách biệt PLANNING (dự báo) và
 * POST_TRIP_ACCOUNTING (sau chuyến) (BRULE-06). - Quãng đường GPS_ACTUAL không nhân DAF (BRULE-11).
 * - Lưu vết Lineage hệ số phát thải (BRULE-12). - Trạng thái BLOCKED khi thiếu hệ số hợp lệ
 * (BRULE-13). - Bất biến kiểm toán với versionNumber tăng dần và đánh dấu SUPERSEDED (BRULE-14).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmissionAccountingService {

  EmissionFactorRepository emissionFactorRepository;
  EmissionCalculationRepository emissionCalculationRepository;
  CarbonMapper carbonMapper;
  CcadroProperties ccadroProperties;

  @lombok.experimental.NonFinal @org.springframework.beans.factory.annotation.Autowired
  org.springframework.beans.factory.ObjectProvider<com.ccadro.carbon.ledger.MeasuredLedgerService>
      ledgerProvider;

  private EmissionCalculationResponse measuredAccounting(UUID tripId) {
    var ledger = ledgerProvider == null ? null : ledgerProvider.getIfAvailable();
    return ledger == null
        ? EmissionCalculationResponse.builder()
            .tripId(tripId)
            .calculationType("POST_TRIP_ACCOUNTING")
            .calculationMethod("RECONCILED_ENERGY_V1")
            .calculationStatus("BLOCKED")
            .blockedReason("No reconciled-energy ledger available")
            .build()
        : ledger.accounting(tripId);
  }

  public List<EmissionFactor> getAllFactors() {
    return emissionFactorRepository.findAll();
  }

  public Optional<EmissionFactor> getFactorByCode(String code) {
    return emissionFactorRepository.findByFactorCode(code);
  }

  public List<EmissionCalculation> getTripCalculations(UUID tripId) {
    return emissionCalculationRepository.findByTripId(tripId);
  }

  public List<EmissionCalculationResponse> getTripCalculationResponses(UUID tripId) {
    var history =
        new ArrayList<>(
            carbonMapper.toResponseList(emissionCalculationRepository.findByTripId(tripId)));
    // Legacy rows remain evidence of historical estimates, never current measured accounting.
    history.forEach(
        c -> {
          if ("POST_TRIP_ACCOUNTING".equals(c.getCalculationType())) {
            c.setCalculationType("POST_TRIP_ESTIMATE");
            c.setDataQualityTier("TIER_2_MODELED_LEGACY");
          }
        });
    history.add(0, measuredAccounting(tripId));
    return history;
  }

  @Transactional
  public EmissionCalculationResponse calculateGlecV3Emissions(EmissionCalculationRequest request) {
    String calcType =
        (request.getCalculationType() != null && !request.getCalculationType().isBlank())
            ? request.getCalculationType().trim().toUpperCase()
            : "POST_TRIP_ACCOUNTING";

    if ("POST_TRIP".equals(calcType)) calcType = "POST_TRIP_ACCOUNTING";
    if ("POST_TRIP_ACCOUNTING".equals(calcType)) return measuredAccounting(request.getTripId());
    if (!java.util.Set.of("PLANNING", "POST_TRIP_ESTIMATE").contains(calcType))
      throw new IllegalArgumentException("Loại tính toán không được hỗ trợ");
    if (request.getEmptyRunningDistanceKm() == null)
      throw new IllegalArgumentException("Declare empty distance explicitly; unknown is not zero");
    if (request.getCargoPayloadTons() == null
        || request.getCargoPayloadTons().signum() < 0
        || request.getTotalDistanceKm() == null
        || request.getTotalDistanceKm().signum() <= 0
        || request.getEmptyRunningDistanceKm() != null
            && request.getEmptyRunningDistanceKm().signum() < 0)
      throw new IllegalArgumentException("Cự ly/tải trọng không hợp lệ");
    List<EmissionCalculation> existingRecords =
        emissionCalculationRepository.findByTripId(request.getTripId());
    int nextVersion =
        existingRecords.stream()
                .mapToInt(r -> r.getVersionNumber() != null ? r.getVersionNumber() : 1)
                .max()
                .orElse(0)
            + 1;

    Optional<EmissionFactor> factorOpt =
        resolveEmissionFactor(request.getFuelType(), request.getEuroStandard());
    if (factorOpt.isEmpty()
        || factorOpt
            .filter(
                f ->
                    f.getDefaultTonneKmFactor() != null
                        && f.getDefaultTonneKmFactor().signum() >= 0
                        && (request.getEmptyRunningDistanceKm() == null
                            || request.getEmptyRunningDistanceKm().signum() == 0
                            || (f.getEmptyFactorKgPerKm() != null
                                && f.getEmptyFactorKgPerKm().signum() >= 0)))
            .isEmpty()) {
      EmissionCalculation blocked = new EmissionCalculation();
      blocked.setTripId(request.getTripId());
      blocked.setCalculationType(calcType);
      blocked.setCalculationMethod("GLEC_V3");
      blocked.setCargoPayloadTons(request.getCargoPayloadTons());
      blocked.setTotalDistanceKm(request.getTotalDistanceKm());
      blocked.setEmptyRunningDistanceKm(
          request.getEmptyRunningDistanceKm() != null
              ? request.getEmptyRunningDistanceKm()
              : BigDecimal.ZERO);
      blocked.setTotalCo2eKg(null);
      blocked.setTtwCo2eKg(null);
      blocked.setWttCo2eKg(null);
      blocked.setWtwCo2eKg(null);
      blocked.setCalculationStatus("BLOCKED");
      blocked.setBlockedReason(
          "BRULE-13: Không tìm thấy hệ số phát thải hợp lệ cho nhiên liệu "
              + request.getFuelType()
              + " / tiêu chuẩn "
              + request.getEuroStandard());
      blocked.setVersionNumber(nextVersion);
      blocked.setCalculatedAt(Instant.now());
      return carbonMapper.toResponse(emissionCalculationRepository.save(blocked));
    }

    EmissionFactor factor = factorOpt.get();

    boolean applyDaf =
        "PLANNING".equalsIgnoreCase(calcType)
            && "GREAT_CIRCLE".equalsIgnoreCase(request.getDistanceSource());
    BigDecimal dafMultiplier =
        applyDaf
            ? BigDecimal.valueOf(ccadroProperties.getCarbon().getDistanceAdjustmentFactor())
            : BigDecimal.ONE;

    BigDecimal effectiveDistanceKm =
        request.getTotalDistanceKm().multiply(dafMultiplier).setScale(3, RoundingMode.HALF_UP);
    BigDecimal tonneKm = request.getCargoPayloadTons().multiply(effectiveDistanceKm);
    BigDecimal loadedCo2Kg = tonneKm.multiply(factor.getDefaultTonneKmFactor());

    BigDecimal emptyKm =
        request.getEmptyRunningDistanceKm() != null
            ? request.getEmptyRunningDistanceKm()
            : BigDecimal.ZERO;
    BigDecimal emptyFactor =
        factor.getEmptyFactorKgPerKm() != null ? factor.getEmptyFactorKgPerKm() : BigDecimal.ZERO;
    BigDecimal emptyCo2Kg = emptyKm.multiply(emptyFactor);

    BigDecimal totalWtw = loadedCo2Kg.add(emptyCo2Kg).setScale(4, RoundingMode.HALF_UP);
    BigDecimal totalTtw = null, totalWtt = null;
    boolean hasSplit =
        emptyKm.signum() == 0
            && "WTW".equals(factor.getAccountingBoundary())
            && factor.getTtwKgPerTonneKm() != null
            && factor.getWttKgPerTonneKm() != null
            && factor.getTtwKgPerTonneKm().signum() >= 0
            && factor.getWttKgPerTonneKm().signum() >= 0
            && factor
                    .getTtwKgPerTonneKm()
                    .add(factor.getWttKgPerTonneKm())
                    .compareTo(factor.getDefaultTonneKmFactor())
                == 0;
    if (hasSplit) {
      totalTtw = tonneKm.multiply(factor.getTtwKgPerTonneKm()).setScale(4, RoundingMode.HALF_UP);
      totalWtt = totalWtw.subtract(totalTtw);
    }

    EmissionCalculation calculation = new EmissionCalculation();
    calculation.setTripId(request.getTripId());
    calculation.setCalculationType(calcType);
    calculation.setCalculationMethod("DISTANCE_FACTOR_ESTIMATE");
    calculation.setCargoPayloadTons(request.getCargoPayloadTons());
    calculation.setTotalDistanceKm(effectiveDistanceKm);
    calculation.setEmptyRunningDistanceKm(emptyKm);
    calculation.setTotalCo2eKg(totalWtw);
    calculation.setTtwCo2eKg(totalTtw);
    calculation.setWttCo2eKg(totalWtt);
    calculation.setWtwCo2eKg("WTW".equals(factor.getAccountingBoundary()) ? totalWtw : null);
    calculation.setAccountingBoundary(factor.getAccountingBoundary());
    calculation.setDataQualityTier("TIER_2_MODELED");
    calculation.setFactorVersion("LEGACY_FACTOR_ID:" + factor.getId());
    calculation.setCalculationStatus("CALCULATED");
    calculation.setIsDafApplied(applyDaf);
    calculation.setVersionNumber(nextVersion);
    calculation.setDetailsJson(
        String.format(
            Locale.ROOT,
            "{\"factorCode\":\"%s\",\"source\":\"%s\",\"tonneKm\":%.3f,\"emptyKm\":%.3f,\"dafApplied\":%b}",
            factor.getFactorCode(),
            factor.getSourceReference(),
            tonneKm,
            emptyKm,
            applyDaf));
    calculation.setCalculatedAt(Instant.now());

    for (EmissionCalculation old : existingRecords) {
      if (calcType.equalsIgnoreCase(old.getCalculationType())
          && "CALCULATED".equalsIgnoreCase(old.getCalculationStatus())) {
        old.setCalculationStatus("SUPERSEDED");
      }
    }
    emissionCalculationRepository.saveAll(existingRecords);

    return carbonMapper.toResponse(emissionCalculationRepository.save(calculation));
  }

  @Transactional
  public EmissionCalculation calculatePlanningCarbon(
      UUID tripId, BigDecimal payloadTons, BigDecimal distanceKm, String factorCode) {
    if (payloadTons == null
        || payloadTons.signum() <= 0
        || distanceKm == null
        || distanceKm.signum() <= 0)
      throw new IllegalArgumentException("Positive payload and distance required");
    EmissionFactor factor =
        emissionFactorRepository
            .findByFactorCode(factorCode)
            .filter(EmissionFactor::isActive)
            .filter(
                f ->
                    f.getDefaultTonneKmFactor() != null
                        && f.getDefaultTonneKmFactor().signum() >= 0)
            .orElseThrow(
                () -> new IllegalArgumentException("Không tìm thấy đúng hệ số được yêu cầu"));

    BigDecimal tonneKmFactor = factor.getDefaultTonneKmFactor();

    BigDecimal tonneKm = payloadTons.multiply(distanceKm);
    BigDecimal totalWtw = tonneKm.multiply(tonneKmFactor).setScale(4, RoundingMode.HALF_UP);
    BigDecimal totalTtw = null, totalWtt = null;

    EmissionCalculation calculation =
        carbonMapper.toPlanningEntity(tripId, payloadTons, distanceKm, totalWtw);
    calculation.setTtwCo2eKg(totalTtw);
    calculation.setWttCo2eKg(totalWtt);
    calculation.setWtwCo2eKg(
        factor != null && "WTW".equals(factor.getAccountingBoundary()) ? totalWtw : null);
    calculation.setAccountingBoundary(
        factor == null ? "UNSPECIFIED" : factor.getAccountingBoundary());
    calculation.setCalculationMethod("DISTANCE_FACTOR_ESTIMATE");
    return emissionCalculationRepository.save(calculation);
  }

  public Optional<EmissionFactor> resolveEmissionFactor(String fuelType, String euroStandard) {
    String cleanFuel = fuelType != null ? fuelType.trim() : "";
    String cleanEuro = euroStandard != null ? euroStandard.trim() : "";
    if (cleanFuel.isEmpty()
        || cleanEuro.isEmpty()
        || "UNKNOWN".equalsIgnoreCase(cleanFuel)
        || "BLOCKED".equalsIgnoreCase(cleanFuel)) {
      return Optional.empty();
    }
    List<EmissionFactor> allFactors = emissionFactorRepository.findAll();

    List<EmissionFactor> matched =
        allFactors.stream()
            .filter(EmissionFactor::isActive)
            .filter(f -> cleanFuel.equalsIgnoreCase(f.getFuelType()))
            .filter(f -> cleanEuro.equalsIgnoreCase(f.getEuroStandard()))
            .toList();
    // Ambiguous vehicle factors must not be selected arbitrarily.
    return matched.size() == 1 ? Optional.of(matched.get(0)) : Optional.empty();
  }
}
