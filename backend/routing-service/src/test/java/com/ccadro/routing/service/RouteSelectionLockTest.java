package com.ccadro.routing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.routing.repository.custom.RouteSelectionLockRepositoryCustomImpl;

class RouteSelectionLockTest {
    @Test
    void initialSelectionRequiresUndispatchedShipmentAndUsesSharedRowLock() {
        var jdbc = mock(JdbcTemplate.class);
        var lock = new RouteSelectionLock(new RouteSelectionLockRepositoryCustomImpl(jdbc));
        UUID id = UUID.randomUUID();
        when(jdbc.queryForList(contains("FOR UPDATE"), eq(id))).thenReturn(List.of(Map.of("status", "DISPATCHED")));
        assertEquals(
                409,
                assertThrows(ResponseStatusException.class, () -> lock.lock(id, true))
                        .getStatusCode()
                        .value());
        assertDoesNotThrow(() -> lock.lock(id, false));
        when(jdbc.queryForList(contains("FOR UPDATE"), eq(id))).thenReturn(List.of(Map.of("status", "PLANNED")));
        assertDoesNotThrow(() -> lock.lock(id, true));
        when(jdbc.queryForObject(contains("FROM dispatch_order"), eq(Integer.class), eq(id)))
                .thenReturn(1);
        assertEquals(
                409,
                assertThrows(ResponseStatusException.class, () -> lock.lock(id, true))
                        .getStatusCode()
                        .value());
        when(jdbc.queryForList(contains("FOR UPDATE"), eq(id))).thenReturn(List.of());
        assertEquals(
                404,
                assertThrows(ResponseStatusException.class, () -> lock.lock(id, false))
                        .getStatusCode()
                        .value());
    }
}
