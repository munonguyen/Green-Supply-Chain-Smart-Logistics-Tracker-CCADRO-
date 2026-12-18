package com.ccadro.carbon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.ccadro.carbon.entity.EmissionCalculation;
import com.ccadro.carbon.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;

class DeclaredCarbonReportTest {
    @Test
    void monthlyReportUsesTripEndAndLatestRevisionAndExcludesBlocked() {
        var repo = mock(EmissionCalculationRepository.class);
        var service = new CarbonReportService(mock(CarbonReportExportRepository.class), repo, new ObjectMapper());
        UUID id = UUID.randomUUID();
        var old = row(id, 1, "269.7197");
        var updated = row(id, 2, "242.7477");
        updated.setCalculatedAt(Instant.parse("2026-12-10T00:00:00Z"));
        when(repo.findAll()).thenReturn(List.of(old, updated));
        assertEquals(new BigDecimal("242.7477"), service.summary("2026-11").get("totalCo2Kg"));
        assertEquals(1, service.summary("2026-11").get("tripCount"));
        assertEquals(0, service.summary("2026-12").get("tripCount"));
        var blocked = row(id, 3, "0");
        blocked.setCalculationStatus("BLOCKED");
        when(repo.findAll()).thenReturn(List.of(old, updated, blocked));
        assertEquals(0, service.summary("2026-11").get("tripCount"));
        assertThrows(
                IllegalArgumentException.class, () -> service.exportAuditReport("test", "CSV", "operator", "2026-11"));
        assertThrows(IllegalArgumentException.class, () -> service.summary("November"));
    }

    private EmissionCalculation row(UUID id, int version, String co2) {
        var r = new EmissionCalculation();
        r.setTripId(id);
        r.setVersionNumber(version);
        r.setCalculationType("POST_TRIP_ACCOUNTING");
        r.setCalculationMethod("FUEL_DECLARED");
        r.setActivityEndedAt(Instant.parse("2026-11-30T23:00:00Z"));
        r.setTtwCo2Kg(new BigDecimal(co2));
        r.setFuelConsumedLiters(new BigDecimal("100"));
        r.setFactorKgCo2PerLiter(new BigDecimal("2.6971966546"));
        r.setFactorSource("https://example.invalid/synthetic");
        r.setFactorVersion("SYNTHETIC");
        return r;
    }
}
