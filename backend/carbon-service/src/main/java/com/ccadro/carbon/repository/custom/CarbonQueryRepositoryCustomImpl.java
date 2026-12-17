package com.ccadro.carbon.repository.custom;

import java.util.Map;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import com.ccadro.carbon.entity.CarbonBenchmark;
import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class CarbonQueryRepositoryCustomImpl implements CarbonQueryRepositoryCustom {
    private final EntityManager em;

    @Override
    public PageResult<CarbonBenchmark> findBenchmarks(PageInput input) {
        return JpaPages.query(em, CarbonBenchmark.class, input, Map.of(), "benchmarkName", false);
    }

    @Override
    public PageResult<CarbonReportExport> findReports(PageInput input) {
        return JpaPages.query(em, CarbonReportExport.class, input, Map.of(), "exportedAt", false);
    }
}
