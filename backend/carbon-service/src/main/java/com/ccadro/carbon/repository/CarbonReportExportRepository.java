package com.ccadro.carbon.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.carbon.entity.CarbonReportExport;

@Repository
public interface CarbonReportExportRepository extends JpaRepository<CarbonReportExport, UUID> {}
