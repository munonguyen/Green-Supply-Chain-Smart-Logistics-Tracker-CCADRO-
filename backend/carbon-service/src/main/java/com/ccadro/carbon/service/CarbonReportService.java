package com.ccadro.carbon.service;

import com.ccadro.carbon.entity.CarbonReportExport;
import com.ccadro.carbon.ledger.MeasuredLedgerService;
import com.ccadro.carbon.repository.CarbonReportExportRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kết xuất báo cáo kiểm toán phát thải ESG kèm mã băm SHA-256 chống chỉnh sửa (UC14). */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CarbonReportService {

  CarbonReportExportRepository carbonReportExportRepository;
  MeasuredLedgerService ledger;

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public CarbonReportExport exportAuditReport(
      String reportName, String exportFormat, String exportedBy, String scope) {
    var frozen = ledger.exportReport(exportedBy, scope);
    var snapshot = (com.fasterxml.jackson.databind.JsonNode) frozen.get("snapshot");
    BigDecimal totalCo2 = snapshot.path("totalCo2eKg").decimalValue();

    CarbonReportExport export = new CarbonReportExport();
    export.setReportName(
        reportName != null && !reportName.isBlank()
            ? reportName
            : "CCADRO-RECONCILED-ENERGY-REPORT");
    export.setExportFormat("JSON");
    export.setFilterParamsJson(
        ledger.encode(
            java.util.Map.of(
                "ledgerReportId",
                frozen.get("id"),
                "boundary",
                "WTW",
                "certification",
                "NOT_ASSERTED")));
    export.setTotalShipmentsCount(
        (int)
            java.util.stream.StreamSupport.stream(
                    snapshot.path("includedRuns").spliterator(), false)
                .map(r -> r.at("/inputSnapshot/trip/shipment_id").asText())
                .distinct()
                .count());
    export.setTotalCo2eKg(totalCo2);
    export.setFileHash(frozen.get("content_hash").toString());
    export.setExportedBy(
        exportedBy != null && !exportedBy.isBlank() ? exportedBy : "SUSTAINABILITY_MANAGER");
    export.setExportedAt(Instant.now());

    return carbonReportExportRepository.save(export);
  }

  public List<CarbonReportExport> getAllReportExports() {
    return carbonReportExportRepository.findAll();
  }
}
