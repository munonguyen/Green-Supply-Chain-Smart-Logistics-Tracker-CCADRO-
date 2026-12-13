package com.ccadro.messaging;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Small shared DB queue: claim -> network outside transaction -> conditional completion. */
public class JdbcRelayQueue {
  public enum Queue {
    PAYMENT("outbox_event", "retry_count", "FAILED_DLQ", true, "aggregate_type='PAYMENT_EVIDENCE'"),
    SHIPMENT(
        "outbox_event",
        "retry_count",
        "FAILED_DLQ",
        true,
        "aggregate_type='DISPATCH_ORDER' AND event_type IN"
            + " ('SHIPMENT_DISPATCHED','SAGA_COMPENSATED')"),
    TRACKING_ALERT(
        "outbox_event", "retry_count", "FAILED_DLQ", true, "aggregate_type='TRACKING_ALERT'"),
    INCIDENT_ALERT(
        "outbox_event", "retry_count", "FAILED_DLQ", true, "aggregate_type='INCIDENT_ALERT'"),
    CONTRACT("contract_mail_outbox", "attempts", "FAILED", false, "1=1"),
    BUSINESS("business_email_outbox", "attempts", "FAILED", true, "1=1");
    final String table, counter, failed, scope;
    final boolean publishedAt;

    Queue(String table, String counter, String failed, boolean publishedAt, String scope) {
      this.table = table;
      this.counter = counter;
      this.failed = failed;
      this.publishedAt = publishedAt;
      this.scope = scope;
    }
  }

  public record Claim(Queue queue, UUID token, Map<String, Object> row) {
    public String id() {
      return row.get("id").toString();
    }

    public int attempt() {
      return ((Number) row.get(queue.counter)).intValue() + 1;
    }
  }

  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;
  private final int leaseSeconds, batchSize;

  public JdbcRelayQueue(JdbcTemplate jdbc, PlatformTransactionManager manager) {
    this(jdbc, manager, 120, 5);
  }

  public JdbcRelayQueue(
      JdbcTemplate jdbc, PlatformTransactionManager manager, int leaseSeconds, int batchSize) {
    if (leaseSeconds < Math.max(60, batchSize * 15 + 30) || batchSize < 1 || batchSize > 10)
      throw new IllegalArgumentException("Invalid relay budget");
    this.jdbc = jdbc;
    this.tx = new TransactionTemplate(manager);
    tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    this.leaseSeconds = leaseSeconds;
    this.batchSize = batchSize;
  }

  public List<Claim> claim(Queue q) {
    return tx.execute(
        status -> {
          jdbc.update(
              "UPDATE "
                  + q.table
                  + " SET status='PENDING',claim_token=NULL,claimed_at=NULL WHERE "
                  + q.scope
                  + " AND status='PROCESSING' AND claimed_at<CURRENT_TIMESTAMP(6)-INTERVAL ?"
                  + " SECOND",
              leaseSeconds);
          var rows =
              jdbc.queryForList(
                  "SELECT * FROM "
                      + q.table
                      + " WHERE "
                      + q.scope
                      + " AND status='PENDING' AND next_attempt_at<=CURRENT_TIMESTAMP(6)"
                      + " ORDER BY next_attempt_at,created_at,id LIMIT ? FOR UPDATE SKIP LOCKED",
                  batchSize);
          var token = UUID.randomUUID();
          for (var row : rows)
            jdbc.update(
                "UPDATE "
                    + q.table
                    + " SET status='PROCESSING',claim_token=?,claimed_at=CURRENT_TIMESTAMP(6) WHERE"
                    + " id=?",
                token.toString(),
                row.get("id"));
          return rows.stream().map(row -> new Claim(q, token, row)).toList();
        });
  }

  public boolean complete(Claim claim, Runnable databaseEffects) {
    return Boolean.TRUE.equals(
        tx.execute(
            status -> {
              Queue q = claim.queue();
              int changed =
                  jdbc.update(
                      "UPDATE "
                          + q.table
                          + " SET status='PUBLISHED',claim_token=NULL,claimed_at=NULL,last_error=NULL"
                          + (q.publishedAt ? ",published_at=CURRENT_TIMESTAMP(6)" : "")
                          + " WHERE id=? AND status='PROCESSING' AND claim_token=?",
                      claim.id(),
                      claim.token().toString());
              if (changed != 1) return false;
              databaseEffects.run();
              return true;
            }));
  }

  public void fail(Claim claim, int maxAttempts, int retrySeconds, String reason) {
    fail(claim, maxAttempts, retrySeconds, reason, () -> {});
  }

  public void fail(
      Claim claim, int maxAttempts, int retrySeconds, String reason, Runnable databaseEffects) {
    Queue q = claim.queue();
    tx.executeWithoutResult(
        status -> {
          int changed =
              jdbc.update(
                  "UPDATE "
                      + q.table
                      + " SET "
                      + q.counter
                      + "=?,status=?,next_attempt_at=CURRENT_TIMESTAMP(6)+INTERVAL ?"
                      + " SECOND,claim_token=NULL,claimed_at=NULL,last_error=? WHERE id=? AND"
                      + " status='PROCESSING' AND claim_token=?",
                  claim.attempt(),
                  claim.attempt() >= maxAttempts ? q.failed : "PENDING",
                  Math.max(1, retrySeconds),
                  reason,
                  claim.id(),
                  claim.token().toString());
          if (changed == 1) databaseEffects.run();
        });
  }

  public boolean retryFailed(Queue q, String id, Runnable audit) {
    return Boolean.TRUE.equals(
        tx.execute(
            status -> {
              int changed =
                  jdbc.update(
                      "UPDATE "
                          + q.table
                          + " SET status='PENDING',"
                          + q.counter
                          + "=0,next_attempt_at=CURRENT_TIMESTAMP(6),claim_token=NULL,claimed_at=NULL,last_error=NULL"
                          + " WHERE id=? AND status=? AND "
                          + q.scope,
                      id,
                      q.failed);
              if (changed != 1) return false;
              audit.run();
              return true;
            }));
  }
}
