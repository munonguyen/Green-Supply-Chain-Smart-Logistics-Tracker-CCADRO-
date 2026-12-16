package com.ccadro.carbon.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.dto.request.FuelCostCalculationRequest;
import com.ccadro.carbon.dto.response.FuelCostCalculationResponse;
import com.ccadro.carbon.entity.FuelPriceCatalog;
import com.ccadro.carbon.exception.AppException;
import com.ccadro.carbon.exception.ErrorCode;
import com.ccadro.carbon.repository.FuelPriceCatalogRepository;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

/**
 * Distance/load estimate with a separate purchase amount; receipts never prove trip consumption.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class FuelCostService {

    FuelPriceCatalogRepository fuelPriceCatalogRepository;

    public List<FuelPriceCatalog> getAllActiveFuels() {
        return fuelPriceCatalogRepository.findAllByIsActiveTrue();
    }

    public FuelCostCalculationResponse calculateFromFuelCostAndTelemetry(FuelCostCalculationRequest request) {
        String fuelTypeCode =
                request.getFuelType() != null && !request.getFuelType().isBlank()
                        ? request.getFuelType().trim().toUpperCase()
                        : "DIESEL_DO_005S";

        FuelPriceCatalog catalog = fuelPriceCatalogRepository
                .findByFuelType(fuelTypeCode)
                .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
                .orElseThrow(() -> new AppException(
                        ErrorCode.EMISSION_FACTOR_NOT_FOUND, "Không có đúng hệ số nhiên liệu yêu cầu"));

        BigDecimal effectiveUnitPrice =
                request.getUnitPriceVnd() != null && request.getUnitPriceVnd().compareTo(BigDecimal.ZERO) > 0
                        ? request.getUnitPriceVnd()
                        : catalog.getUnitPriceVnd();

        // 1. Định mức tiêu hao theo GPS và tải trọng hàng hóa (TIER_2_MODELED)
        BigDecimal baseRate = catalog.getEmptyConsumptionPer100km()
                .add(catalog.getLoadedPenaltyPerTon100km().multiply(request.getCargoWeightTons()));
        BigDecimal estimatedLiters = request.getDistanceKm()
                .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                .multiply(baseRate)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal actualLiters = estimatedLiters;
        String calculationMethod = "TIER_2_MODELED";
        BigDecimal variancePct = null;
        boolean anomalyWarning = false;
        BigDecimal purchasedLiters = request.getActualFuelCostVnd() != null
                        && request.getActualFuelCostVnd().signum() > 0
                ? request.getActualFuelCostVnd().divide(effectiveUnitPrice, 6, RoundingMode.HALF_UP)
                : null;
        // 3. Tính toán phát thải GLEC v3: TTW, WTT, WTW
        BigDecimal ttwCo2eKg =
                actualLiters.multiply(catalog.getTtwKgCo2PerUnit()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal wttCo2eKg =
                actualLiters.multiply(catalog.getWttKgCo2PerUnit()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal wtwCo2eKg = ttwCo2eKg.add(wttCo2eKg);

        return FuelCostCalculationResponse.builder()
                .fuelType(catalog.getFuelType())
                .displayName(catalog.getDisplayName())
                .unit(catalog.getUnit())
                .effectiveUnitPriceVnd(effectiveUnitPrice)
                .calculatedFuelLiters("LITER".equalsIgnoreCase(catalog.getUnit()) ? actualLiters : null)
                .calculatedConsumptionAmount(actualLiters)
                .purchasedFuelAmount(purchasedLiters)
                .measurementVerified(false)
                .limitations("Số tiền mua nhiên liệu không xác định tiêu thụ của chuyến. Cần bộ đếm CAN hoặc cân"
                        + " bằng bồn được đối chiếu. Mô hình cự ly/tải trọng chưa dùng ùn tắc.")
                .estimatedFuelLiters(estimatedLiters)
                .variancePct(variancePct)
                .fuelAnomalyWarning(anomalyWarning)
                .calculationMethod(calculationMethod)
                .ttwCo2eKg(ttwCo2eKg)
                .wttCo2eKg(wttCo2eKg)
                .wtwCo2eKg(wtwCo2eKg)
                .build();
    }
}
