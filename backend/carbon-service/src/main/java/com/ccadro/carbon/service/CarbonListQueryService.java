package com.ccadro.carbon.service;

import java.util.*;

import jakarta.persistence.EntityManager;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.entity.CarbonBenchmark;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class CarbonListQueryService {
    private final EntityManager em;
    private final TripCarbonAccess access;

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public PageResult<CarbonBenchmark> benchmarks(PageInput input, ServiceActor caller) {
        access.staff(caller.scope());
        return JpaPages.query(em, CarbonBenchmark.class, input, Map.of(), "benchmarkName", false);
    }

    @PreAuthorize(ServicePermissions.CARBON_READ)
    public PageResult<CarbonReportExport> reports(PageInput input, ServiceActor caller) {
        access.staff(caller.scope());
        return JpaPages.query(em, CarbonReportExport.class, input, Map.of(), "exportedAt", false);
    }
}
