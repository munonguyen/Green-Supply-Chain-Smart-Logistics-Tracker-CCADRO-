package com.ccadro.carbon.energy;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.carbon.repository.custom.EnergyRepositoryCustomImpl;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.tracing.Tracer;

class EnergyServiceTest {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final EnergyService service =
            new EnergyService(new EnergyRepositoryCustomImpl(jdbc), new ObjectMapper(), mock(Tracer.class), 30);

    @Test
    void customerCannotReadFleetFuelEvidence() {
        var error = assertThrows(ResponseStatusException.class, () -> service.overview("ROLE_CUSTOMER"));
        assertEquals(403, error.getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void submitterCannotApproveTheirOwnObservationWithDifferentUsernameCase() {
        UUID id = UUID.randomUUID();
        when(jdbc.queryForList(anyString(), eq(id)))
                .thenReturn(List.of(Map.of("status", "SUBMITTED", "submitted_by", "Admin")));
        var error = assertThrows(
                ResponseStatusException.class,
                () -> service.review(
                        id, new EnergyDtos.Review(true, "Reviewed original CAN export"), "admin", "ROLE_ADMIN"));
        assertEquals(422, error.getStatusCode().value());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void finishedObservationCannotBeApprovedAgain() {
        UUID id = UUID.randomUUID();
        when(jdbc.queryForList(anyString(), eq(id)))
                .thenReturn(List.of(Map.of("status", "APPROVED", "submitted_by", "driver")));
        assertThrows(
                ResponseStatusException.class,
                () -> service.review(
                        id,
                        new EnergyDtos.Review(true, "Reviewed original CAN export"),
                        "auditor",
                        "ROLE_ESG_AUDITOR"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void dispatcherCannotCreateOrValidateTheirOwnFuelModel() {
        assertThrows(
                ResponseStatusException.class,
                () -> service.validate(UUID.randomUUID(), "dispatcher", "ROLE_DISPATCHER"));
        verifyNoInteractions(jdbc);
    }
}
