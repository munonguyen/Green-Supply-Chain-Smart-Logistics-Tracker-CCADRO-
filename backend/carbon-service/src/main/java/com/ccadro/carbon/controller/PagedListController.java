package com.ccadro.carbon.controller;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.carbon.entity.CarbonBenchmark;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.carbon.service.CarbonListQueryService;
import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PagedListController {
    CarbonListQueryService application;

    @GetMapping("/carbon/benchmarks/page")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public PageEnvelope<PageResult<CarbonBenchmark>> benchmarks(
            @ModelAttribute PageInput input, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.benchmarks(input, caller));
    }

    @GetMapping("/carbon/reports/page")
    @PreAuthorize(ServicePermissions.CARBON_READ)
    public PageEnvelope<PageResult<CarbonReportExport>> reports(
            @ModelAttribute PageInput input, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.reports(input, caller));
    }
}
