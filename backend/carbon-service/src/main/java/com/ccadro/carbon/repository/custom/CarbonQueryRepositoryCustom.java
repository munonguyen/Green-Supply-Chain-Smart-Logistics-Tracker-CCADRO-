package com.ccadro.carbon.repository.custom;

import com.ccadro.carbon.entity.CarbonBenchmark;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface CarbonQueryRepositoryCustom {
    PageResult<CarbonBenchmark> findBenchmarks(PageInput input);

    PageResult<CarbonReportExport> findReports(PageInput input);
}
