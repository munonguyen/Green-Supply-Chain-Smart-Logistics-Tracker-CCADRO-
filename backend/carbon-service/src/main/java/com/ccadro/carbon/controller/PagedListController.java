package com.ccadro.carbon.controller;

import com.ccadro.carbon.entity.CarbonBenchmark;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.pagination.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Transactional(
    readOnly = true,
    isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class PagedListController {
  private final EntityManager em;

  @GetMapping("/carbon/benchmarks/page")
  public PageEnvelope<PageResult<CarbonBenchmark>> benchmarks(@ModelAttribute PageInput input) {
    return PageEnvelope.of(
        JpaPages.query(em, CarbonBenchmark.class, input, Map.of(), "benchmarkName", false));
  }

  @GetMapping("/carbon/reports/page")
  public PageEnvelope<PageResult<CarbonReportExport>> reports(@ModelAttribute PageInput input) {
    return PageEnvelope.of(
        JpaPages.query(em, CarbonReportExport.class, input, Map.of(), "exportedAt", false));
  }
}
