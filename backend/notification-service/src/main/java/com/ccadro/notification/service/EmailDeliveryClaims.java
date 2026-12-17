package com.ccadro.notification.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.ccadro.notification.repository.custom.EmailDeliveryClaimsRepositoryCustom;
import com.ccadro.notification.repository.projection.EmailInbox;

import lombok.RequiredArgsConstructor;

/** Commit ownership before external delivery, even when called from a Kafka transaction. */
@Component
@RequiredArgsConstructor
public class EmailDeliveryClaims {
    private final EmailDeliveryClaimsRepositoryCustom queries;

    private final PlatformTransactionManager manager;

    @Value("${ccadro.email.processing-timeout-seconds:120}")
    private int timeout = 120;

    public void recover(EmailInbox inbox) {
        queries.markStaleDeliveries(timeout, inbox);
    }

    public void complete(Runnable operation) {
        var tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.executeWithoutResult(status -> operation.run());
    }

    public record StatusClaim(UUID token, long version, Map<String, Object> row) {}

    public List<StatusClaim> claimCallbacks() {
        var tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return tx.execute(status -> {
            queries.updatePaymentEmailInbox(timeout);
            var rows = queries.lockPaymentEmailInbox();
            UUID token = UUID.randomUUID();
            for (var row : rows)
                queries.updatePaymentEmailInboxForClaimCallbacks(token.toString(), row.get("event_id"));
            return rows.stream()
                    .map(row -> new StatusClaim(token, ((Number) row.get("status_version")).longValue(), row))
                    .toList();
        });
    }

    public void completeCallback(StatusClaim claim) {
        // A newer provider state may arrive during the send. Keep that newer callback pending.
        queries.updatePaymentEmailInboxForCompleteCallback(
                claim.version(), claim.row().get("event_id"), claim.token().toString());
    }

    public void failCallback(StatusClaim claim) {
        queries.updatePaymentEmailInboxForFailCallback(
                claim.row().get("event_id"), claim.token().toString());
    }

    public List<Map<String, Object>> claim(EmailInbox inbox, UUID id) {
        var tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return tx.execute(status -> {
            var rows = queries.lockPendingDeliveries(inbox, id);
            for (var row : rows) queries.markDeliveryProcessing(row.get(inbox.key), inbox);
            return rows;
        });
    }
}
