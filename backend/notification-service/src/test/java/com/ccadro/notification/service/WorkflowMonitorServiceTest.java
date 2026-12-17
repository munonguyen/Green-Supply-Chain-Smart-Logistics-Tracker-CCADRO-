package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.notification.repository.custom.WorkflowMonitorRepositoryCustomImpl;

class WorkflowMonitorServiceTest {
    @Test
    void customerOrPartialAdminNameCannotReadCrossCompanyOperations() {
        var jdbc = mock(JdbcTemplate.class);
        var email = mock(BusinessEmailService.class);
        var monitor = new WorkflowMonitorService(new WorkflowMonitorRepositoryCustomImpl(jdbc), email);
        for (String scope : new String[] {"ROLE_CUSTOMER", "ROLE_ADMINISTRATOR", "ROLE_DISPATCHER", ""}) {
            var error = assertThrows(ResponseStatusException.class, () -> monitor.snapshot(scope));
            assertEquals(403, error.getStatusCode().value());
        }
        verifyNoInteractions(jdbc, email);
    }
}
