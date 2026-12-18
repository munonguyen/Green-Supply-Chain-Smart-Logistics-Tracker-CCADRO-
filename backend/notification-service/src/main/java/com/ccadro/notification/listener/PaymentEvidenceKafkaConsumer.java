package com.ccadro.notification.listener;

import java.util.UUID;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.notification.dto.request.PaymentEvidenceRequest;
import com.ccadro.notification.service.PaymentEvidenceEmailWorker;
import com.ccadro.notification.service.PaymentEvidenceInbox;
import com.ccadro.observability.PermanentMessageException;
import com.fasterxml.jackson.databind.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEvidenceKafkaConsumer {
    private final PaymentEvidenceInbox inbox;
    private final PaymentEvidenceEmailWorker emailWorker;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${ccadro.kafka.payment-evidence-topic:ccadro.payment.evidence.v1}",
            groupId = "${spring.kafka.consumer.group-id:notification-service-group}",
            containerFactory = "financialKafkaListenerContainerFactory")
    public void onPaymentEvidenceMessage(String payload) {
        try {
            JsonNode node = objectMapper.readTree(payload);
            UUID id = UUID.fromString(node.path("evidenceId").asText());
            inbox.accept(
                    id,
                    new PaymentEvidenceRequest(
                            text(node, "recipientEmail"),
                            text(node, "subject"),
                            text(node, "snapshotJson"),
                            text(node, "snapshotSha256"),
                            text(node, "htmlContent"),
                            text(node, "htmlSha256"),
                            text(node, "contractNumber"),
                            text(node, "transactionCode"),
                            text(node, "contractPdfBase64"),
                            text(node, "contractPdfSha256"),
                            text(node, "receiptPdfBase64"),
                            text(node, "receiptPdfSha256")));
            // ACK is for the committed inbox, not for a network call to the email provider.
            log.info("event=payment.evidence.accepted evidence_id={} delivery=QUEUED", id);
        } catch (ResponseStatusException error) {
            if (error.getStatusCode().is4xxClientError())
                throw new PermanentMessageException("Evidence validation rejected", error);
            throw error;
        } catch (IllegalArgumentException | com.fasterxml.jackson.core.JsonProcessingException error) {
            throw new PermanentMessageException("Invalid payment evidence message", error);
        }
    }

    private static String text(JsonNode node, String key) {
        return node.path(key).isMissingNode() || node.path(key).isNull()
                ? null
                : node.path(key).asText();
    }
}
