package com.ccadro.notification.service;

import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.ccadro.notification.dto.request.SendEmailRequest;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ContractMailWorker {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final TransactionalEmailService email;
    private final EmailDeliveryClaims claims;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ccadro.observability.TraceCarrier traces;

    @Value("${ccadro.contract.portal-url:}")
    private String portal;

    @Value("${ccadro.contract.mail-max-attempts:10}")
    private int maxAttempts;

    @Value("${ccadro.contract.mail-retry-seconds:60}")
    private int retrySeconds;

    @KafkaListener(
            containerFactory = "financialKafkaListenerContainerFactory",
            topics = "${ccadro.contract.mail-topic:ccadro.contract.mail.v1}",
            groupId = "${ccadro.contract.mail-group:contract-mail}",
            properties = {"auto.offset.reset=earliest", "enable.auto.commit=false"})
    @Transactional
    public void accept(String payload) throws Exception {
        var node = json.readTree(payload);
        UUID id = UUID.fromString(node.path("id").asText());
        if (node.path("recipientEmail").asText().isBlank()
                || node.path("pdf").asText().isBlank())
            throw new IllegalArgumentException("Invalid contract mail event");
        jdbc.update(
                "INSERT INTO contract_mail_inbox (id, payload_json) VALUES (?, CAST(? AS JSON)) ON DUPLICATE KEY UPDATE id=contract_mail_inbox.id",
                id,
                payload);
        if (traces != null)
            jdbc.update(
                    "UPDATE contract_mail_inbox SET traceparent=coalesce(traceparent,?) WHERE id=?",
                    traces.parent(),
                    id);
    }

    @Scheduled(fixedDelayString = "${ccadro.contract.mail-poll-ms:5000}")
    public void deliver() {
        claims.recover(EmailDeliveryClaims.Inbox.CONTRACT);
        // Provider configuration is required. A sandbox outcome must never become SENT.
        if (!email.isLiveProviderConfigured() || portal.isBlank()) return;
        var rows = claims.claim(EmailDeliveryClaims.Inbox.CONTRACT, null);
        for (var row : rows) {
            try (var trace =
                    traces == null ? null : traces.resume((String) row.get("traceparent"), "email.contract.deliver")) {
                com.ccadro.notification.dto.response.EmailDispatchResponse response;
                try {
                    var node = json.readTree(row.get("payload_json").toString());
                    String number = node.path("contractNumber").asText();
                    var request = new SendEmailRequest();
                    request.setToEmail(node.path("recipientEmail").asText());
                    request.setSubject(
                            ("MASTER_MSA".equals(node.path("contractType").asText())
                                            ? "Hợp đồng hợp tác chính thức "
                                            : "Hợp đồng vận tải từng chuyến ")
                                    + number);
                    request.setHtmlContent("<p>Kính gửi Quý doanh nghiệp,</p><p>Vui lòng kiểm tra hợp đồng "
                            + HtmlUtils.htmlEscape(number)
                            + " đính kèm, ký bởi người đại diện đã được duyệt và gửi lại bản PDF có chữ ký"
                            + " tại <a href=\""
                            + HtmlUtils.htmlEscape(portal)
                            + "\">cổng khách hàng</a>.</p><p>Bản gửi lại sẽ được kiểm tra nội dung và chữ ký"
                            + " trước khi xác nhận hợp đồng. Quý doanh nghiệp có thể kiểm tra tiến độ trong mục"
                            + " Hợp đồng.</p>");
                    request.setAttachments(List.of(Map.of(
                            "name", "contract.pdf", "content", node.path("pdf").asText())));
                    request.setIdempotencyKey(row.get("id").toString());
                    request.setCategory("PAYMENT_EVIDENCE"); // Reuse provider ambiguity handling.
                    request.setReferenceCode(number);
                    response = email.sendEmail(request);
                } catch (Exception e) {
                    int attempts = ((Number) row.get("attempts")).intValue() + 1;
                    jdbc.update(
                            "UPDATE contract_mail_inbox SET attempts = ?, status = ?, next_attempt_at = CURRENT_TIMESTAMP() + INTERVAL ? SECOND WHERE id = ? AND status = 'PROCESSING'",
                            attempts,
                            attempts >= maxAttempts ? "FAILED" : "PENDING",
                            retrySeconds,
                            row.get("id"));
                    continue;
                }
                // Persist outside the send catch. A database failure leaves the committed claim for review.
                boolean accepted = "LIVE".equals(response.getMode()) && "SENT".equals(response.getStatus());
                jdbc.update(
                        "UPDATE contract_mail_inbox SET status=?,provider_message_id=?,sent_at=CASE WHEN ? THEN"
                                + " now() ELSE NULL END WHERE id=? AND status='PROCESSING'",
                        accepted ? "SENT" : "REVIEW_REQUIRED",
                        response.getMessageId(),
                        accepted,
                        row.get("id"));
            }
        }
    }
}
