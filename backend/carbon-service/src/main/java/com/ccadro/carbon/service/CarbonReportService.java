package com.ccadro.carbon.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.entity.*;
import com.ccadro.carbon.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CarbonReportService {
    private final CarbonReportExportRepository reports;
    private final EmissionCalculationRepository calculations;
    private final ObjectMapper json;

    public Map<String, Object> summary(String month) {
        return summary(month, null);
    }

    public Map<String, Object> summary(String month, Set<UUID> allowedTrips) {
        YearMonth period = null;
        if (month != null && !month.isBlank()) {
            try {
                period = YearMonth.parse(month);
            } catch (Exception e) {
                throw new IllegalArgumentException("Tháng phải có dạng YYYY-MM");
            }
        }
        var latest = new HashMap<UUID, EmissionCalculation>();
        for (var row : calculations.findAll())
            if ("POST_TRIP_ACCOUNTING".equals(row.getCalculationType()))
                latest.merge(row.getTripId(), row, (a, b) -> version(a) > version(b) ? a : b);
        var rows = new ArrayList<Map<String, Object>>();
        BigDecimal total = BigDecimal.ZERO;
        for (var row : latest.values()) {
            if (allowedTrips != null && !allowedTrips.contains(row.getTripId())) continue;
            if (!"CALCULATED".equals(row.getCalculationStatus())
                    || !"FUEL_DECLARED".equals(row.getCalculationMethod())
                    || row.getTtwCo2Kg() == null
                    || row.getActivityEndedAt() == null) continue;
            if (period != null
                    && !period.equals(YearMonth.from(row.getActivityEndedAt().atZone(ZoneOffset.UTC)))) continue;
            rows.add(Map.of(
                    "tripId",
                    row.getTripId(),
                    "version",
                    row.getVersionNumber(),
                    "completedAt",
                    row.getActivityEndedAt().toString(),
                    "liters",
                    row.getFuelConsumedLiters(),
                    "ttwCo2Kg",
                    row.getTtwCo2Kg(),
                    "factorKgCo2PerLiter",
                    row.getFactorKgCo2PerLiter(),
                    "factorSource",
                    row.getFactorSource(),
                    "factorVersion",
                    row.getFactorVersion()));
            total = total.add(row.getTtwCo2Kg());
        }
        rows.sort(Comparator.comparing(r -> r.get("tripId").toString()));
        return Map.of(
                "scope",
                "TTW_CO2",
                "label",
                "Ước tính CO₂ từ nhiên liệu khai báo",
                "month",
                period == null ? "ALL" : period.toString(),
                "timeZone",
                "UTC",
                "tripCount",
                rows.size(),
                "totalCo2Kg",
                total,
                "rows",
                rows,
                "certification",
                "NOT_ASSERTED");
    }

    @Transactional
    public CarbonReportExport exportAuditReport(String name, String format, String actor, String month) {
        var snapshot = summary(month);
        if (((Number) snapshot.get("tripCount")).intValue() == 0)
            throw new IllegalArgumentException("Chưa có kết quả nhiên liệu hợp lệ để xuất; không xuất số 0 giả");
        var out = new CarbonReportExport();
        out.setReportName(name == null || name.isBlank() ? "Ước tính CO₂ TTW" : name);
        out.setExportFormat(format == null ? "CSV" : format.toUpperCase(Locale.ROOT));
        out.setExportedBy(actor);
        out.setExportedAt(Instant.now());
        out.setTotalShipmentsCount(((Number) snapshot.get("tripCount")).intValue());
        out.setTotalCo2eKg(null);
        out.setTotalCo2Kg((BigDecimal) snapshot.get("totalCo2Kg"));
        try {
            String payload = json.writeValueAsString(snapshot);
            out.setFilterParamsJson(payload);
            out.setFileHash(HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8))));
        } catch (Exception e) {
            throw new IllegalStateException("Không tạo được báo cáo", e);
        }
        return reports.save(out);
    }

    public List<CarbonReportExport> getAllReportExports() {
        return reports.findAll();
    }

    private int version(EmissionCalculation r) {
        return r.getVersionNumber() == null ? 0 : r.getVersionNumber();
    }
}
