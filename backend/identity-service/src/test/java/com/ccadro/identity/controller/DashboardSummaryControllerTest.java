package com.ccadro.identity.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.ccadro.identity.service.DashboardSummaryService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

class DashboardSummaryControllerTest {
  @Test
  void operationSummaryDoesNotExposeFinancialOrIdentityData() {
    var jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForMap(anyString())).thenReturn(Map.of("shipments", 42000L));
    var controller = new DashboardSummaryController(new DashboardSummaryService(jdbc));
    for (String role : new String[] {"ROLE_OPERATOR", "ROLE_DISPATCHER"}) {
      var result = controller.operations(role).result();
      assertEquals(42000L, ((Map<?, ?>) result.get("counts")).get("shipments"));
      assertFalse(result.containsKey("finance"));
      assertFalse(result.containsKey("users"));
    }
    var sql = ArgumentCaptor.forClass(String.class);
    verify(jdbc, times(2)).queryForMap(sql.capture());
    assertTrue(
        sql.getAllValues().stream()
            .noneMatch(q -> q.contains("payment_transactions") || q.contains("FROM users")));
  }

  @Test
  void customerCannotReadGlobalOperationalCounts() {
    var jdbc = mock(JdbcTemplate.class);
    var controller = new DashboardSummaryController(new DashboardSummaryService(jdbc));
    for (String role : new String[] {"ROLE_CUSTOMER", "ROLE_ADMINISTRATOR", ""})
      assertThrows(RuntimeException.class, () -> controller.operations(role));
    verifyNoInteractions(jdbc);
  }
}
