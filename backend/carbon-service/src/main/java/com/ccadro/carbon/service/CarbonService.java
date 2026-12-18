package com.ccadro.carbon.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.dto.request.FuelCostCalculationRequest;
import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.ccadro.carbon.dto.response.FuelCostCalculationResponse;
import com.ccadro.carbon.dto.response.PodResponse;
import com.ccadro.carbon.entity.*;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

/** Facade for delivery evidence, planning estimates, declared diesel TTW CO2 and reports.
 * Actor/ownership checks are enforced by TripCarbonAccess at the API/write boundaries.
 * The advanced energy-model validation workspace remains a separate optional workflow.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CarbonService {

    FuelCostService fuelCostService;
    PodService podService;
    EmissionAccountingService emissionAccountingService;
    CarbonBenchmarkService carbonBenchmarkService;
    CarbonReportService carbonReportService;

    // --- 1. Fuel Price Catalog & Multi-fuel model (TASK-18) ---
    public List<FuelPriceCatalog> getAllActiveFuels() {
        return fuelCostService.getAllActiveFuels();
    }

    public FuelCostCalculationResponse calculateFromFuelCostAndTelemetry(FuelCostCalculationRequest request) {
        return fuelCostService.calculateFromFuelCostAndTelemetry(request);
    }

    // --- 2. Electronic Proof of Delivery (ePOD - UC11) ---
    @Transactional
    public PodResponse submitPod(PodSubmissionRequest request, String actor, String scope) {
        return podService.submit(request, actor, scope);
    }

    // --- 3. GLEC v3 Emission Accounting (UC12) ---
    public List<EmissionFactor> getAllFactors() {
        return emissionAccountingService.getAllFactors();
    }

    public Optional<EmissionFactor> getFactorByCode(String code) {
        return emissionAccountingService.getFactorByCode(code);
    }

    public List<EmissionCalculation> getTripCalculations(UUID tripId) {
        return emissionAccountingService.getTripCalculations(tripId);
    }

    public List<EmissionCalculationResponse> getTripCalculationResponses(UUID tripId) {
        return emissionAccountingService.getTripCalculationResponses(tripId);
    }

    @Transactional
    public EmissionCalculationResponse calculateGlecV3Emissions(
            EmissionCalculationRequest request, String actor, String scope) {
        return emissionAccountingService.calculateGlecV3Emissions(request, actor, scope);
    }

    // --- 4. Corridor Benchmarking (UC13) ---
    public List<CarbonBenchmark> getAllBenchmarks() {
        return carbonBenchmarkService.getAllBenchmarks();
    }

    @Transactional
    public CarbonBenchmarkResult evaluateTripBenchmark(UUID tripId) {
        return carbonBenchmarkService.evaluateTripBenchmark(tripId);
    }

    public List<CarbonBenchmarkResult> getBenchmarkResultsByTrip(UUID tripId) {
        return carbonBenchmarkService.getBenchmarkResultsByTrip(tripId);
    }

    // --- 5. ESG Audit Report Export (UC14) ---
    @Transactional
    public CarbonReportExport exportAuditReport(
            String reportName, String exportFormat, String exportedBy, String month) {
        return carbonReportService.exportAuditReport(reportName, exportFormat, exportedBy, month);
    }

    public List<CarbonReportExport> getAllReportExports() {
        return carbonReportService.getAllReportExports();
    }
}
