package com.ccadro.incident.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.incident.repository.custom.IncidentActorAccessRepositoryCustomImpl;

class IncidentActorAccessTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final IncidentActorAccess access =
            new IncidentActorAccess(new IncidentActorAccessRepositoryCustomImpl(jdbc));

    @Test
    void foreignDriverAndForeignTripAreDeniedBeforeWrite() {
        UUID own = UUID.randomUUID(), trip = UUID.randomUUID();
        when(jdbc.queryForList(anyString(), eq("driver"))).thenReturn(List.of(Map.of("id", own.toString())));
        assertEquals(
                403,
                assertThrows(
                                ResponseStatusException.class,
                                () -> access.requireOwner(UUID.randomUUID(), trip, "driver", "ROLE_DRIVER"))
                        .getStatusCode()
                        .value());
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(trip), eq(own.toString())))
                .thenReturn(0);
        assertThrows(ResponseStatusException.class, () -> access.requireOwner(own, trip, "driver", "ROLE_DRIVER"));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(trip), eq(own.toString())))
                .thenReturn(1);
        assertDoesNotThrow(() -> access.requireOwner(own, trip, "driver", "ROLE_DRIVER"));
        assertEquals(own, access.driverFilter("driver", "ROLE_DRIVER"));
    }

    @Test
    void onlyExactStaffRolesCanReviewAndDriverMustHaveUniqueProfile() {
        assertNull(access.driverFilter("operator", "ROLE_OPERATOR"));
        access.staff("operator", "ROLE_OPERATOR");
        assertThrows(ResponseStatusException.class, () -> access.staff("driver", "ROLE_DRIVER"));
        assertThrows(ResponseStatusException.class, () -> access.staff("x", "ROLE_ADMIN_FAKE"));
        assertThrows(ResponseStatusException.class, () -> access.driverFilter("missing", "ROLE_DRIVER"));
    }
}
