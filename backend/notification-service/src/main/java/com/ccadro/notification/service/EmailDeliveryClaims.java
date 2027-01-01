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
    if (inbox == Inbox.PAYMENT) {
      jdbc.update(
          "UPDATE payment_email_inbox SET status='REVIEW_REQUIRED',last_error='Interrupted delivery; check provider before retry',status_callback_pending=true WHERE status='PROCESSING' AND processing_started_at<now()-INTERVAL ? SECOND",
          timeout);
    } else {
      jdbc.update(
          "UPDATE contract_mail_inbox SET status='REVIEW_REQUIRED',last_error='Interrupted delivery; check provider before retry' WHERE status='PROCESSING' AND processing_started_at<now()-INTERVAL ? SECOND",
          timeout);
    }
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
          List<Map<String, Object>> rows;
          if (inbox == Inbox.PAYMENT) {
            rows = id == null
                ? jdbc.queryForList("SELECT * FROM payment_email_inbox WHERE status='PENDING' AND next_attempt_at<=now() ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED")
                : jdbc.queryForList("SELECT * FROM payment_email_inbox WHERE status='PENDING' AND next_attempt_at<=now() AND event_id=? ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED", id);
            for (var row : rows) {
              jdbc.update(
                  "UPDATE payment_email_inbox SET status='PROCESSING',processing_started_at=now(),attempts=attempts+1 WHERE event_id=?",
                  row.get("event_id"));
            }
          } else {
            rows = id == null
                ? jdbc.queryForList("SELECT * FROM contract_mail_inbox WHERE status='PENDING' AND next_attempt_at<=now() ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED")
                : jdbc.queryForList("SELECT * FROM contract_mail_inbox WHERE status='PENDING' AND next_attempt_at<=now() AND id=? ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED", id);
            for (var row : rows) {
              jdbc.update(
                  "UPDATE contract_mail_inbox SET status='PROCESSING',processing_started_at=now(),attempts=attempts+1 WHERE id=?",
                  row.get("id"));
            }
          }
          return rows;
        });
  }
}
