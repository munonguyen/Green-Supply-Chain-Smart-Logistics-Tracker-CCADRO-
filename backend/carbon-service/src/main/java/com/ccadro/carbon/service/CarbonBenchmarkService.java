package com.ccadro.carbon.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.entity.CarbonBenchmark;
import com.ccadro.carbon.entity.CarbonBenchmarkResult;
import com.ccadro.carbon.entity.EmissionCalculation;
import com.ccadro.carbon.exception.AppException;
import com.ccadro.carbon.exception.ErrorCode;
import com.ccadro.carbon.repository.CarbonBenchmarkRepository;
import com.ccadro.carbon.repository.CarbonBenchmarkResultRepository;
import com.ccadro.carbon.repository.EmissionCalculationRepository;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

/**
 * Đối chuẩn hiệu quả giảm phát thải trên hành lang logistics (Corridor Benchmarking - UC13): - So
 * sánh phát thải thực tế với cơ sở BAU/Shortest/Fastest. - Giữ nguyên kết quả âm hoặc chưa kết luận
 * để đảm bảo tính liêm chính kiểm toán (BRULE-15).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CarbonBenchmarkService {

    CarbonBenchmarkRepository carbonBenchmarkRepository;
    CarbonBenchmarkResultRepository carbonBenchmarkResultRepository;
    EmissionCalculationRepository emissionCalculationRepository;

    public List<CarbonBenchmark> getAllBenchmarks() {
        return carbonBenchmarkRepository.findAll();
    }

    @Transactional
    public CarbonBenchmarkResult evaluateTripBenchmark(UUID tripId) {
        List<EmissionCalculation> calcs = emissionCalculationRepository.findByTripId(tripId);
        EmissionCalculation activeCalc = calcs.stream()
                .filter(c -> "CALCULATED".equalsIgnoreCase(c.getCalculationStatus()))
                .filter(c -> !"PLANNING".equalsIgnoreCase(c.getCalculationType()))
                .max(Comparator.comparingInt(c -> c.getVersionNumber() != null ? c.getVersionNumber() : 1))
                .or(() -> calcs.stream()
                        .filter(c -> "CALCULATED".equalsIgnoreCase(c.getCalculationStatus()))
                        .max(Comparator.comparingInt(c -> c.getVersionNumber() != null ? c.getVersionNumber() : 1)))
                .orElseThrow(() -> new AppException(
                        ErrorCode.EMISSION_CALCULATION_FAILED,
                        "Chưa có kết quả kế toán phát thải hợp lệ cho chuyến đi: " + tripId));

        if (activeCalc.getTotalCo2eKg() == null)
            throw new IllegalArgumentException("CO₂ TTW không thể đối chuẩn trực tiếp với CO₂e của hành lang");

        CarbonBenchmark corridor = carbonBenchmarkRepository.findAll().stream()
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.CORRIDOR_BENCHMARK_NOT_FOUND));

        BigDecimal tonneKm = activeCalc.getCargoPayloadTons().multiply(activeCalc.getTotalDistanceKm());
        BigDecimal baselineCo2Kg =
                tonneKm.multiply(corridor.getAverageCo2ePerTonneKm()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal ccadroCo2Kg = activeCalc.getTotalCo2eKg();

        BigDecimal reductionPercent = BigDecimal.ZERO;
        if (baselineCo2Kg.compareTo(BigDecimal.ZERO) > 0) {
            reductionPercent = baselineCo2Kg
                    .subtract(ccadroCo2Kg)
                    .divide(baselineCo2Kg, 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100))
                    .setScale(2, RoundingMode.HALF_UP);
        }

        // BRULE-15: Không ẩn giấu kết quả âm hoặc bất lợi
        String comparability =
                "INCONCLUSIVE"; // Corridor/boundary match is not established by choosing the first catalog
        // row.
        String notes = "Chỉ tham khảo hệ số danh mục; chưa đối chiếu cùng hành lang, đơn vị và phạm vi phát thải.";

        CarbonBenchmarkResult result = new CarbonBenchmarkResult();
        result.setTripId(tripId);
        result.setBenchmarkCorridorId(corridor.getId());
        result.setBenchmarkType("EX_POST_MODELLED");
        result.setBaselineRouteType("BAU_CONVENTIONAL");
        result.setBaselineCo2eKg(baselineCo2Kg);
        result.setCcadroCo2eKg(ccadroCo2Kg);
        result.setCarbonReductionPercent(null);
        result.setComparabilityStatus(comparability);
        result.setConfidenceScore(null);
        result.setLimitationsNotes(
                "Chưa xác minh cùng hành lang, đơn vị và phạm vi WTW; không khẳng định tỷ lệ giảm hoặc độ"
                        + " tin cậy. "
                        + notes);
        result.setEvaluatedAt(Instant.now());

        return carbonBenchmarkResultRepository.save(result);
    }

    public List<CarbonBenchmarkResult> getBenchmarkResultsByTrip(UUID tripId) {
        return carbonBenchmarkResultRepository.findByTripId(tripId);
    }
}
