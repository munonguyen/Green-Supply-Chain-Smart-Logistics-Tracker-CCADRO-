package com.ccadro.notification.service;

import static com.ccadro.security.support.TestActors.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.messaging.JdbcRelayQueue;
import com.ccadro.notification.dto.request.RelayRetryRequest;
import com.ccadro.notification.repository.custom.RelayRecoveryRepositoryCustomImpl;

class RelayRecoverySecurityTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void operatorCannotListOrRetryAndAdminCannotResetPaymentProviderState() {
        var queue = mock(JdbcRelayQueue.class);
        var jdbc = mock(JdbcTemplate.class);
        var controller =
                secured(new RelayRecoveryApplicationService(new RelayRecoveryRepositoryCustomImpl(jdbc), queue));
        var id = UUID.randomUUID();
        authenticate(actor("operator", "ROLE_OPERATOR"));
        assertThrows(AccessDeniedException.class, () -> controller.failed(actor("operator", "ROLE_OPERATOR")));
        authenticate(actor("driver", "ROLE_DRIVER"));
        assertThrows(
                AccessDeniedException.class,
                () -> controller.retry(
                        "TRACKING_ALERT", id, new RelayRetryRequest("Synthetic"), actor("driver", "ROLE_DRIVER")));
        authenticate(actor("admin", "ROLE_ADMIN"));
        assertThrows(
                ResponseStatusException.class,
                () -> controller.retry(
                        "PAYMENT_EVIDENCE", id, new RelayRetryRequest("Synthetic"), actor("admin", "ROLE_ADMIN")));
        verifyNoInteractions(queue, jdbc);
    }
}
