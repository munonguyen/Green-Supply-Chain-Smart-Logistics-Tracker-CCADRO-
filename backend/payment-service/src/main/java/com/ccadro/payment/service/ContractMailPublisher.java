package com.ccadro.payment.service;

import com.ccadro.payment.configuration.EvidenceProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ContractMailPublisher {
  private final JdbcTemplate jdbc;
  private final KafkaTemplate<String, String> kafka;
  private final ObjectMapper json;
  private final EvidenceProperties properties;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private com.ccadro.observability.TraceCarrier traces;

  @Value("${ccadro.contract.mail-topic:ccadro.contract.mail.v1}")
  private String topic;

  @Scheduled(fixedDelayString = "${ccadro.contract.mail-poll-ms:5000}")
  @Transactional
  public void publish() {
    if (!properties.isKafkaEnabled()) return;
    var rows =
        jdbc.queryForList(
            """
            SELECT m.*,r.issued_pdf,c.contract_type
            FROM contract_mail_outbox m
            JOIN b2b_contracts c ON c.contract_number=m.contract_number
            JOIN contract_review r ON r.contract_number=m.contract_number
            WHERE m.status='PENDING'
              AND m.next_attempt_at<=now()
            ORDER BY m.created_at
            LIMIT 10
            FOR
            UPDATE OF m SKIP LOCKED
            """);
    for (var row : rows) {
      try(var trace=traces==null?null:traces.resume((String)row.get("traceparent"),"outbox.contract.publish")) {
        var payload = new LinkedHashMap<String, Object>();
        payload.put("id", row.get("id").toString());
        payload.put("contractNumber", row.get("contract_number"));
        payload.put("contractType", row.get("contract_type"));
        payload.put("recipientEmail", row.get("recipient_email"));
        payload.put("pdf", Base64.getEncoder().encodeToString((byte[]) row.get("issued_pdf")));
        kafka
            .send(topic, row.get("contract_number").toString(), json.writeValueAsString(payload))
            .get(5, TimeUnit.SECONDS);
        jdbc.update(
            "UPDATE contract_mail_outbox SET status='PUBLISHED',last_error=NULL WHERE id=?",
            row.get("id"));
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        markContractMailRetry(row);
      } catch (Exception e) {
        markContractMailRetry(row);
      }
    }
  }

  private void markContractMailRetry(Map<String, Object> row) {
    int attempts = ((Number) row.get("attempts")).intValue() + 1;
    jdbc.update(
        "UPDATE contract_mail_outbox SET attempts = ?, status = ?, next_attempt_at = CURRENT_TIMESTAMP() + INTERVAL ? SECOND, last_error = ? WHERE id = ?",
        attempts,
        attempts >= properties.getMaxAttempts() ? "FAILED" : "PENDING",
        properties.getRetrySeconds(),
        "Kafka publication failed",
        row.get("id"));
  }
}
