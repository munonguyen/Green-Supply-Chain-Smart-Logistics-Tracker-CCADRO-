package com.ccadro.carbon.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.carbon.dto.response.CarbonBenchmarkResponse;
import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.ccadro.carbon.entity.CarbonBenchmarkResult;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.carbon.mapper.CarbonMapper;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CarbonApplicationService {
    CarbonMapper carbonMapper;
    CarbonReportService reporting;
    CarbonService carbonService;
    TripCarbonAccess access;

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public List<EmissionCalculationResponse> getTripCalculations(UUID tripId, ServiceActor caller) {
        access.context(tripId, caller.username(), caller.scope(), false);
        return carbonService.getTripCalculationResponses(tripId);
    }

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public List<CarbonBenchmarkResult> getTripBenchmarkResults(UUID tripId, ServiceActor caller) {
        access.context(tripId, caller.username(), caller.scope(), false);
        return carbonService.getBenchmarkResultsByTrip(tripId);
    }

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public List<CarbonBenchmarkResponse> getBenchmarks(ServiceActor caller) {
        access.staff(caller.scope());
        return carbonService.getAllBenchmarks().stream()
                .map(carbonMapper::toBenchmarkResponse)
                .toList();
    }

    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public CarbonBenchmarkResult evaluateTripBenchmark(UUID tripId, ServiceActor caller) {
        access.staff(caller.scope());
        return carbonService.evaluateTripBenchmark(tripId);
    }

    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public CarbonReportExport exportReport(String reportName, String exportFormat, String month, ServiceActor caller) {
        access.staff(caller.scope());
        return carbonService.exportAuditReport(reportName, exportFormat, caller.username(), month);
    }

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public java.util.Map<String, Object> ownSummary(String month, ServiceActor caller) {
        return reporting.summary(month, access.customerTrips(caller.username(), caller.scope()));
    }

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public java.util.Map<String, Object> summary(String month, ServiceActor caller) {
        access.staff(caller.scope());
        return reporting.summary(month);
    }

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public List<CarbonReportExport> getReports(ServiceActor caller) {
        access.staff(caller.scope());
        return carbonService.getAllReportExports();
    }
}
