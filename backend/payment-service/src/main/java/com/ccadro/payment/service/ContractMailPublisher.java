package com.ccadro.payment.service;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ccadro.messaging.JdbcRelayQueue;
import com.ccadro.messaging.KafkaPayloadLimit;
import com.ccadro.observability.PermanentMessageException;
import com.ccadro.observability.TraceCarrier;
import com.ccadro.payment.configuration.EvidenceProperties;
import com.ccadro.payment.repository.custom.ContractMailPublisherRepositoryCustom;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ContractMailPublisher {
    private final ContractMailPublisherRepositoryCustom queries;

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final EvidenceProperties properties;
    private final JdbcRelayQueue queue;

    @Autowired(required = false)
    private TraceCarrier traces;

    @Value("${ccadro.contract.mail-topic:ccadro.contract.mail.v1}")
    private String topic;

    @Scheduled(fixedDelayString = "${ccadro.contract.mail-poll-ms:5000}")
    public void publish() {
        if (!properties.isKafkaEnabled()) return;
        for (var claim : queue.claim(JdbcRelayQueue.Queue.CONTRACT)) {
            var row = claim.row();
            try (var trace =
                    traces == null ? null : traces.resume((String) row.get("traceparent"), "outbox.contract.publish")) {
                var document = queries.findContractReview(row.get("contract_number"));
                var payload = new LinkedHashMap<String, Object>();
                payload.put("id", row.get("id").toString());
                payload.put("contractNumber", row.get("contract_number"));
                payload.put("contractType", document.get("contract_type"));
                payload.put("recipientEmail", row.get("recipient_email"));
                payload.put("pdf", Base64.getEncoder().encodeToString((byte[]) document.get("issued_pdf")));
                String encoded = json.writeValueAsString(payload);
                KafkaPayloadLimit.verify(encoded);
                kafka.send(topic, row.get("contract_number").toString(), encoded)
                        .get(5, TimeUnit.SECONDS);
                queue.complete(claim, () -> {});
            } catch (Exception e) {
                queue.fail(
                        claim,
                        e instanceof PermanentMessageException ? 1 : properties.getMaxAttempts(),
                        properties.getRetrySeconds(),
                        e instanceof PermanentMessageException ? e.getMessage() : "Kafka publication failed");
            }
        }
    }
}
