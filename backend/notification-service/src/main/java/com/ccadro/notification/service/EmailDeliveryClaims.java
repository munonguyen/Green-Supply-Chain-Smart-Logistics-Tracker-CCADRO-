package com.ccadro.notification.service;

import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;

/** Commit ownership before external delivery, even when called from a Kafka transaction. */
@Component
@RequiredArgsConstructor
public class EmailDeliveryClaims {
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager manager;

    @Value("${ccadro.email.processing-timeout-seconds:120}")
    private int timeout = 120;

    public enum Inbox {
        CONTRACT("contract_mail_inbox", "id"),
        PAYMENT("payment_email_inbox", "event_id");
        final String table;
        final String key;

        Inbox(String table, String key) {
            this.table = table;
            this.key = key;
        }
    }

    public void recover(Inbox inbox) {
        jdbc.update(
                "UPDATE "
                        + inbox.table
                        + " SET status='REVIEW_REQUIRED',last_error='Interrupted delivery; check provider"
                        + " before retry'"
                        + (inbox == Inbox.PAYMENT ? ",status_callback_pending=true" : "")
                        + " WHERE status='PROCESSING' AND processing_started_at<now(6)-INTERVAL ? SECOND",
                timeout);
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
            jdbc.update(
                    "UPDATE payment_email_inbox SET callback_claim_token=NULL,callback_claimed_at=NULL"
                            + " WHERE callback_claimed_at<now(6)-INTERVAL ? SECOND",
                    timeout);
            var rows = jdbc.queryForList("SELECT * FROM payment_email_inbox WHERE status_callback_pending AND"
                    + " callback_claim_token IS NULL AND callback_next_attempt_at<=now(6) AND"
                    + " status IN ('PROVIDER_ACCEPTED','REVIEW_REQUIRED','FAILED') ORDER BY"
                    + " callback_next_attempt_at,created_at,event_id LIMIT 5 FOR UPDATE SKIP"
                    + " LOCKED");
            UUID token = UUID.randomUUID();
            for (var row : rows)
                jdbc.update(
                        "UPDATE payment_email_inbox SET callback_claim_token=?,callback_claimed_at=now(6)"
                                + " WHERE event_id=?",
                        token.toString(),
                        row.get("event_id"));
            return rows.stream()
                    .map(row -> new StatusClaim(token, ((Number) row.get("status_version")).longValue(), row))
                    .toList();
        });
    }

    public void completeCallback(StatusClaim claim) {
        // A newer provider state may arrive during the send. Keep that newer callback pending.
        jdbc.update(
                "UPDATE payment_email_inbox SET"
                        + " status_callback_pending=IF(status_version=?,false,status_callback_pending),callback_claim_token=NULL,callback_claimed_at=NULL"
                        + " WHERE event_id=? AND callback_claim_token=?",
                claim.version(),
                claim.row().get("event_id"),
                claim.token().toString());
    }

    public void failCallback(StatusClaim claim) {
        jdbc.update(
                "UPDATE payment_email_inbox SET"
                        + " callback_claim_token=NULL,callback_claimed_at=NULL,callback_next_attempt_at=now(6)+INTERVAL"
                        + " 60 SECOND WHERE event_id=? AND callback_claim_token=?",
                claim.row().get("event_id"),
                claim.token().toString());
    }

    public List<Map<String, Object>> claim(Inbox inbox, UUID id) {
        var tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return tx.execute(status -> {
            String sql = "SELECT * FROM "
                    + inbox.table
                    + " WHERE status='PENDING' AND next_attempt_at<=now(6)"
                    + (id == null ? "" : " AND " + inbox.key + "=?")
                    + " ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED";
            var rows = id == null ? jdbc.queryForList(sql) : jdbc.queryForList(sql, id);
            for (var row : rows)
                jdbc.update(
                        "UPDATE "
                                + inbox.table
                                + " SET status='PROCESSING',processing_started_at=now(6),attempts=attempts+1"
                                + " WHERE "
                                + inbox.key
                                + "=?",
                        row.get(inbox.key));
            return rows;
        });
    }
}
