package com.ccadro.carbon.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.ccadro.carbon.entity.CarbonBenchmarkResult;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CarbonApplicationService {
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
}
