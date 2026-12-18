package com.ccadro.shipment.saga;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.shipment.entity.SagaStateLog;

class DispatchClaimTest {
    @Test
    void staleWorkerCannotCommitAfterRecoveryOrLeaseExpiry() {
        UUID original = UUID.randomUUID();
        var saga = new SagaStateLog();
        saga.setClaimToken(original);
        saga.setClaimExpiresAt(Instant.now().plusSeconds(120));
        saga.setSagaStatus("STARTED");
        assertDoesNotThrow(() -> TripDispatchSagaOrchestrator.requireClaim(saga, original));
        saga.setClaimToken(UUID.randomUUID());
        assertThrows(ResponseStatusException.class, () -> TripDispatchSagaOrchestrator.requireClaim(saga, original));
        saga.setClaimToken(original);
        saga.setClaimExpiresAt(Instant.now().minusSeconds(1));
        assertThrows(ResponseStatusException.class, () -> TripDispatchSagaOrchestrator.requireClaim(saga, original));
        saga.setClaimExpiresAt(Instant.now().plusSeconds(120));
        saga.setSagaStatus("RECOVERY_REQUIRED");
        assertThrows(ResponseStatusException.class, () -> TripDispatchSagaOrchestrator.requireClaim(saga, original));
    }
}
