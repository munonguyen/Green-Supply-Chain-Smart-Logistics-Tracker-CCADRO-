package com.ccadro.carbon.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.carbon.dto.ApiResponse;
import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.dto.request.FuelCostCalculationRequest;
import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.dto.response.CarbonBenchmarkResponse;
import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.ccadro.carbon.dto.response.FuelCostCalculationResponse;
import com.ccadro.carbon.dto.response.PodResponse;
import com.ccadro.carbon.entity.CarbonBenchmarkResult;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.carbon.entity.EmissionFactor;
import com.ccadro.carbon.entity.FuelPriceCatalog;
import com.ccadro.carbon.mapper.CarbonMapper;
import com.ccadro.carbon.service.CarbonApplicationService;
import com.ccadro.carbon.service.CarbonService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/carbon")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Carbon Accounting & Benchmark",
        description = "UC11, UC12, UC13, UC14 - ePOD, GLEC v3 carbon accounting (WTW/TTW/WTT), corridor"
                + " benchmarking & audit export (BRULE-06, 11, 12, 13, 14, 15)")
@PreAuthorize(ServicePermissions.ADMIN)
public class CarbonController {
    private final CarbonApplicationService application;

    CarbonService carbonService;
    CarbonMapper carbonMapper;
    com.ccadro.carbon.service.TripCarbonAccess access;
    com.ccadro.carbon.service.CarbonReportService reporting;

    @GetMapping("/factors")
    @Operation(summary = "List emission factors with GLEC v3 lineage (UC12, BRULE-12)")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<List<EmissionFactor>> getFactors() {
        return ApiResponse.success(carbonService.getAllFactors());
    }

    @PostMapping("/pod")
    @Operation(summary = "Record delivery evidence; whole-trip completion and carbon are separate")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public ApiResponse<PodResponse> submitPod(
            @Valid @RequestBody PodSubmissionRequest request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã xác nhận giao hàng; chưa kết thúc cả chuyến hoặc tính CO₂",
                carbonService.submitPod(request, caller.username(), caller.scope()));
    }

    @PostMapping("/calculate")
    @Operation(
            summary = "Estimate declared diesel TTW CO2 after whole-trip completion, or distance-based" + " planning")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public ApiResponse<EmissionCalculationResponse> calculateEmissions(
            @Valid @RequestBody EmissionCalculationRequest request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã xử lý yêu cầu ước tính phát thải",
                carbonService.calculateGlecV3Emissions(request, caller.username(), caller.scope()));
    }

    @GetMapping("/trips/{tripId}")
    @Operation(summary = "Get emission calculation audit trail for a trip (UC12, BRULE-14)")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<List<EmissionCalculationResponse>> getTripCalculations(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getTripCalculations(tripId, caller));
    }

    @GetMapping("/benchmarks")
    @Operation(summary = "List corridor carbon benchmarks (UC13)")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<List<CarbonBenchmarkResponse>> getBenchmarks(@AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.scope());
        return ApiResponse.success(carbonService.getAllBenchmarks().stream()
                .map(carbonMapper::toBenchmarkResponse)
                .toList());
    }

    @PostMapping("/benchmarks/evaluate/{tripId}")
    @Operation(summary = "Evaluate trip carbon performance against corridor baseline (UC13, BRULE-15)")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public ApiResponse<CarbonBenchmarkResult> evaluateTripBenchmark(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.scope());
        return ApiResponse.success(
                "Đối chuẩn hiệu quả giảm phát thải hành lang thành công", carbonService.evaluateTripBenchmark(tripId));
    }

    @GetMapping("/benchmarks/trips/{tripId}")
    @Operation(summary = "Get corridor benchmark comparison results for trip (UC13, BRULE-15)")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<List<CarbonBenchmarkResult>> getTripBenchmarkResults(
            @PathVariable UUID tripId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getTripBenchmarkResults(tripId, caller));
    }

    @PostMapping("/reports/export")
    @Operation(summary = "Export a declared CO2 TTW estimate snapshot with a content hash; no certification")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public ApiResponse<CarbonReportExport> exportReport(
            @RequestParam(required = false) String reportName,
            @RequestParam(required = false, defaultValue = "CSV") String exportFormat,
            @RequestParam(required = false) String month,
            @AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.scope());
        return ApiResponse.success(
                "Kết xuất báo cáo kiểm toán phát thải ESG thành công",
                carbonService.exportAuditReport(reportName, exportFormat, caller.username(), month));
    }

    @GetMapping("/my-summary")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<java.util.Map<String, Object>> ownSummary(
            @RequestParam(required = false) String month, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(reporting.summary(month, access.customerTrips(caller.username(), caller.scope())));
    }

    @GetMapping("/summary")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<java.util.Map<String, Object>> summary(
            @RequestParam(required = false) String month, @AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.scope());
        return ApiResponse.success(reporting.summary(month));
    }

    @GetMapping("/reports")
    @Operation(summary = "List exported ESG carbon audit reports (UC14)")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<List<CarbonReportExport>> getReports(@AuthenticationPrincipal ServiceActor caller) {
        access.staff(caller.scope());
        return ApiResponse.success(carbonService.getAllReportExports());
    }

    @GetMapping("/fuels")
    @Operation(summary = "List 7 transportation fuel price & GLEC v3 emission factor catalogs (TASK-18)")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public ApiResponse<List<FuelPriceCatalog>> getFuels() {
        return ApiResponse.success(carbonService.getAllActiveFuels());
    }

    @PostMapping("/calculate/fuel-cost")
    @Operation(
            summary = "Calculate GLEC v3 emissions from actual fuel cost (VND) -> Liters and detect fuel"
                    + " invoice fraud (TASK-18)")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public ApiResponse<FuelCostCalculationResponse> calculateFromFuelCost(
            @Valid @RequestBody FuelCostCalculationRequest request) {
        return ApiResponse.success(
                "Tính toán phát thải từ chi phí tiêu thụ nhiên liệu thành công",
                carbonService.calculateFromFuelCostAndTelemetry(request));
    }
}
