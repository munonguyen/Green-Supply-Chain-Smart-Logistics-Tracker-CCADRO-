package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;

import com.ccadro.notification.repository.custom.EmailDeliveryClaimsRepositoryCustomImpl;
import com.ccadro.notification.repository.projection.EmailInbox;

class EmailDeliveryClaimsTest {
    @Test
    void claimCommitsInIndependentTransactionBeforeReturningDeliveryJob() {
        var jdbc = mock(JdbcTemplate.class);
        var manager = mock(PlatformTransactionManager.class);
        var status = new SimpleTransactionStatus();
        when(manager.getTransaction(any())).thenReturn(status);
        var id = UUID.randomUUID();
        when(jdbc.queryForList(anyString())).thenReturn(List.of(Map.of("id", id)));
        var claims = new EmailDeliveryClaims(new EmailDeliveryClaimsRepositoryCustomImpl(jdbc), manager);
        var rows = claims.claim(EmailInbox.CONTRACT, null);
        assertEquals(id, rows.get(0).get("id"));
        var order = inOrder(manager, jdbc);
        order.verify(manager)
                .getTransaction(
                        argThat(d -> d.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        order.verify(jdbc).queryForList(contains("FOR UPDATE SKIP LOCKED"));
        order.verify(jdbc).update(contains("status='PROCESSING'"), eq(id));
        order.verify(manager).commit(status);
    }
}
