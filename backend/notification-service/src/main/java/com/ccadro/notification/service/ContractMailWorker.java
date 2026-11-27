package com.ccadro.notification.service;

import com.ccadro.notification.dto.request.SendEmailRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

@Component
@RequiredArgsConstructor
public class ContractMailWorker {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final TransactionalEmailService email;

  @Value("${ccadro.contract.portal-url:}")
  private String portal;

  @Value("${ccadro.contract.mail-max-attempts:10}")
  private int maxAttempts;

  @Value("${ccadro.contract.mail-retry-seconds:60}")
  private int retrySeconds;

  @KafkaListener(
      topics = "${ccadro.contract.mail-topic:ccadro.contract.mail.v1}",
      groupId = "contract-mail",
      properties = {"auto.offset.reset=earliest", "enable.auto.commit=false"})
  @Transactional
  public void accept(String payload) throws Exception {
    var node = json.readTree(payload);
    UUID id = UUID.fromString(node.path("id").asText());
    if (node.path("recipientEmail").asText().isBlank() || node.path("pdf").asText().isBlank())
      throw new IllegalArgumentException("Invalid contract mail event");
    jdbc.update(
        "INSERT INTO contract_mail_inbox(id,payload_json) VALUES (?,CAST(? AS jsonb)) ON"
            + " CONFLICT(id) DO NOTHING",
        id,
        payload);
  }

  @Scheduled(fixedDelayString = "${ccadro.contract.mail-poll-ms:5000}")
  @Transactional
  public void deliver() {
    // Provider configuration is required. A sandbox outcome must never become SENT.
    if (!email.isLiveProviderConfigured() || portal.isBlank()) return;
    var rows =
        jdbc.queryForList(
            "SELECT id,payload_json::text AS payload,attempts FROM contract_mail_inbox WHERE"
                + " status='PENDING' AND next_attempt_at<=now() ORDER BY created_at LIMIT 10 FOR"
                + " UPDATE SKIP LOCKED");
    for (var row : rows) {
      try {
        var node = json.readTree(row.get("payload").toString());
        String number = node.path("contractNumber").asText();
        var request = new SendEmailRequest();
        request.setToEmail(node.path("recipientEmail").asText());
        request.setSubject(
            ("MASTER_MSA".equals(node.path("contractType").asText())
                    ? "Hợp đồng hợp tác chính thức "
                    : "Hợp đồng vận tải từng chuyến ")
                + number);
        request.setHtmlContent(
            "<p>Kính gửi Quý doanh nghiệp,</p><p>Vui lòng kiểm tra hợp đồng "
                + HtmlUtils.htmlEscape(number)
                + " đính kèm, ký bởi người đại diện đã được duyệt và gửi lại bản PDF có chữ ký"
                + " tại <a href=\""
                + HtmlUtils.htmlEscape(portal)
                + "\">cổng khách hàng</a>.</p><p>Bản gửi lại sẽ được kiểm tra nội dung và chữ ký"
                + " trước khi xác nhận hợp đồng. Quý doanh nghiệp có thể kiểm tra tiến độ trong mục"
                + " Hợp đồng.</p>");
        request.setAttachments(
            List.of(Map.of("name", "contract.pdf", "content", node.path("pdf").asText())));
        request.setIdempotencyKey(row.get("id").toString());
        request.setCategory("PAYMENT_EVIDENCE"); // Reuse provider ambiguity handling.
        request.setReferenceCode(number);
        var response = email.sendEmail(request);
        jdbc.update(
            "UPDATE contract_mail_inbox SET status=? WHERE id=?",
            "SENT".equals(response.getStatus()) ? "SENT" : "REVIEW_REQUIRED",
            row.get("id"));
      } catch (Exception e) {
        int attempts = ((Number) row.get("attempts")).intValue() + 1;
        jdbc.update(
            "UPDATE contract_mail_inbox SET attempts=?,status=?,next_attempt_at=now()+(? * interval"
                + " '1 second') WHERE id=?",
            attempts,
            attempts >= maxAttempts ? "FAILED" : "PENDING",
            retrySeconds,
            row.get("id"));
      }
    }
  }
}
