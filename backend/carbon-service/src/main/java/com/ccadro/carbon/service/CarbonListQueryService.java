package com.ccadro.carbon.service;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.entity.CarbonBenchmark;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.carbon.repository.custom.CarbonQueryRepositoryCustom;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class CarbonListQueryService {
    private final CarbonQueryRepositoryCustom queries;

    private final TripCarbonAccess access;

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public PageResult<CarbonBenchmark> benchmarks(PageInput input, ServiceActor caller) {
        access.staff(caller.scope());
        return queries.findBenchmarks(input, Map.of());
    }

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public PageResult<CarbonReportExport> reports(PageInput input, ServiceActor caller) {
        access.staff(caller.scope());
        return queries.findReports(input, Map.of());
    }
}
