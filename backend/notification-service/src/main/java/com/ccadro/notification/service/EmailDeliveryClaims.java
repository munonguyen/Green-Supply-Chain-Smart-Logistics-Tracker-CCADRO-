package com.ccadro.notification.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Commit ownership before external delivery, even when called from a Kafka transaction. */
@Component
@RequiredArgsConstructor
public class EmailDeliveryClaims {
  private final JdbcTemplate jdbc;
  private final PlatformTransactionManager manager;

  @Value("${ccadro.email.processing-timeout-seconds:120}")
  private int timeout;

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
            + " WHERE status='PROCESSING' AND processing_started_at<now()-(? * interval '1"
            + " second')",
        timeout);
  }

  public void complete(Runnable operation) {
    var tx = new TransactionTemplate(manager);
    tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    tx.executeWithoutResult(status -> operation.run());
  }

  public List<Map<String, Object>> claim(Inbox inbox, UUID id) {
    var tx = new TransactionTemplate(manager);
    tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    return tx.execute(
        status -> {
          String sql =
              "SELECT * FROM "
                  + inbox.table
                  + " WHERE status='PENDING' AND next_attempt_at<=now()"
                  + (id == null ? "" : " AND " + inbox.key + "=?")
                  + " ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED";
          var rows = id == null ? jdbc.queryForList(sql) : jdbc.queryForList(sql, id);
          for (var row : rows)
            jdbc.update(
                "UPDATE "
                    + inbox.table
                    + " SET status='PROCESSING',processing_started_at=now(),attempts=attempts+1"
                    + " WHERE "
                    + inbox.key
                    + "=?",
                row.get(inbox.key));
          return rows;
        });
  }
}
