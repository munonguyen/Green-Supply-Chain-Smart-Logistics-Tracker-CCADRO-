package com.ccadro.identity.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ccadro.identity.repository.custom.DashboardSummaryRepositoryCustomImpl;
import com.ccadro.identity.service.DashboardSummaryService;

class DashboardSummaryControllerTest {
    @Test
    void operationSummaryDoesNotExposeFinancialOrIdentityData() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForMap(anyString())).thenReturn(Map.of("shipments", 42000L));
        var controller = new DashboardSummaryService(new DashboardSummaryRepositoryCustomImpl(jdbc));
        for (String role : new String[] {"ROLE_OPERATOR", "ROLE_DISPATCHER"}) {
            var result = controller.operations();
            assertEquals(42000L, ((Map<?, ?>) result.get("counts")).get("shipments"));
            assertFalse(result.containsKey("finance"));
            assertFalse(result.containsKey("users"));
        }
        var sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(2)).queryForMap(sql.capture());
        assertTrue(sql.getAllValues().stream()
                .noneMatch(q -> q.contains("payment_transactions") || q.contains("FROM users")));
    }
}
