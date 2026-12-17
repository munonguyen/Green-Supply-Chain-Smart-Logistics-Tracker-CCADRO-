package com.ccadro.shipment.saga;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.shipment.entity.DispatchOrder;
import com.ccadro.shipment.entity.SagaStateLog;
import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.repository.DispatchOrderRepository;
import com.ccadro.shipment.repository.SagaStateLogRepository;
import com.ccadro.shipment.repository.ShipmentRepository;
import com.ccadro.shipment.repository.custom.DispatchRecoveryRepositoryCustomImpl;

class DispatchRecoveryTest {
    private final ShipmentRepository shipments = mock(ShipmentRepository.class);
    private final DispatchOrderRepository orders = mock(DispatchOrderRepository.class);
    private final SagaStateLogRepository sagas = mock(SagaStateLogRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final DispatchRecoveryService service =
            new DispatchRecoveryService(new DispatchRecoveryRepositoryCustomImpl(jdbc), shipments, orders, sagas);
    private final UUID shipment = UUID.randomUUID();
    private final DispatchOrder order = new DispatchOrder();
    private final SagaStateLog saga = new SagaStateLog();
    private static final String REASON = "Synthetic reconciliation evidence";

    @BeforeEach
    void fixture() {
        order.setShipmentId(shipment);
        order.setStatus("PROCESSING");
        order.setDriverId(UUID.randomUUID());
        order.setVehicleId(UUID.randomUUID());
        saga.setId(UUID.randomUUID());
        saga.setSagaStatus("STARTED");
        saga.setClaimToken(UUID.randomUUID());
        saga.setUpdatedAt(Instant.now());
    }

    private void persisted() {
        when(jdbc.queryForList(anyString(), eq(String.class), eq("CODE"))).thenReturn(List.of(shipment.toString()));
        when(shipments.findForDispatch(shipment)).thenReturn(Optional.of(new Shipment()));
        when(orders.findByDispatchCode("CODE")).thenReturn(Optional.of(order));
        when(sagas.findFirstByShipmentIdOrderByCreatedAtDesc(shipment)).thenReturn(Optional.of(saga));
    }

    @Test
    void nonAdminCannotInspectOrMutateRecoveryState() {
        assertEquals(
                403,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.recover("CODE", "operator", "ROLE_OPERATOR", REASON))
                        .getStatusCode()
                        .value());
        verifyNoInteractions(jdbc, shipments, orders, sagas);
    }

    @Test
    void liveClaimCannotBeStolenEvenByAdmin() {
        persisted();
        saga.setClaimExpiresAt(Instant.now().plusSeconds(120));
        assertEquals(
                409,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.recover("CODE", "admin", "ROLE_ADMIN", REASON))
                        .getStatusCode()
                        .value());
        verify(sagas, never()).save(any());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void expiredLegacyClaimIsFencedAndAuditedWithoutReleasingResources() {
        persisted();
        saga.setUpdatedAt(Instant.now().minusSeconds(600));
        UUID original = saga.getClaimToken();
        service.recover("CODE", "admin", "ROLE_ADMIN", REASON);
        assertNotEquals(original, saga.getClaimToken());
        assertNull(saga.getClaimExpiresAt());
        assertEquals("RECOVERY_REQUIRED", saga.getSagaStatus());
        verify(jdbc).update(contains("INSERT INTO dispatch_recovery_audit"), any(Object[].class));
        verify(shipments, never()).save(any());
    }

    @Test
    void hiddenLegacyTripCannotBeAutomaticallyRecovered() {
        persisted();
        saga.setUpdatedAt(Instant.now().minusSeconds(600));
        when(jdbc.queryForObject(contains("AND is_deleted"), eq(Integer.class), eq(shipment)))
                .thenReturn(1);
        assertEquals(
                409,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.recover("CODE", "admin", "ROLE_ADMIN", REASON))
                        .getStatusCode()
                        .value());
        verify(sagas, never()).save(any());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void mismatchedRemoteTripRequiresManualReconciliation() {
        persisted();
        saga.setUpdatedAt(Instant.now().minusSeconds(600));
        when(jdbc.queryForList(contains("FROM trip"), eq(shipment)))
                .thenReturn(List.of(Map.of(
                        "vehicle_id",
                        UUID.randomUUID().toString(),
                        "driver_id",
                        order.getDriverId().toString(),
                        "status",
                        "SCHEDULED")));
        assertEquals(
                409,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.recover("CODE", "admin", "ROLE_ADMIN", REASON))
                        .getStatusCode()
                        .value());
        verify(sagas, never()).save(any());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }
}
