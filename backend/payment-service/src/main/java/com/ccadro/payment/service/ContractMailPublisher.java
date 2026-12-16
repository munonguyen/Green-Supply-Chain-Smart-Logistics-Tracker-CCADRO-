package com.ccadro.payment.service;

import java.util.*;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ccadro.payment.configuration.EvidenceProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ContractMailPublisher {
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final EvidenceProperties properties;
    private final com.ccadro.messaging.JdbcRelayQueue queue;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ccadro.observability.TraceCarrier traces;

    @Value("${ccadro.contract.mail-topic:ccadro.contract.mail.v1}")
    private String topic;

    @Scheduled(fixedDelayString = "${ccadro.contract.mail-poll-ms:5000}")
    public void publish() {
        if (!properties.isKafkaEnabled()) return;
        for (var claim : queue.claim(com.ccadro.messaging.JdbcRelayQueue.Queue.CONTRACT)) {
            var row = claim.row();
            try (var trace =
                    traces == null ? null : traces.resume((String) row.get("traceparent"), "outbox.contract.publish")) {
                var document = jdbc.queryForMap(
                        "SELECT r.issued_pdf,c.contract_type FROM contract_review r JOIN b2b_contracts c"
                                + " USING(contract_number) WHERE r.contract_number=?",
                        row.get("contract_number"));
                var payload = new LinkedHashMap<String, Object>();
                payload.put("id", row.get("id").toString());
                payload.put("contractNumber", row.get("contract_number"));
                payload.put("contractType", document.get("contract_type"));
                payload.put("recipientEmail", row.get("recipient_email"));
                payload.put("pdf", Base64.getEncoder().encodeToString((byte[]) document.get("issued_pdf")));
                String encoded = json.writeValueAsString(payload);
                com.ccadro.messaging.KafkaPayloadLimit.verify(encoded);
                kafka.send(topic, row.get("contract_number").toString(), encoded)
                        .get(5, TimeUnit.SECONDS);
                queue.complete(claim, () -> {});
            } catch (Exception e) {
                queue.fail(
                        claim,
                        e instanceof com.ccadro.observability.PermanentMessageException
                                ? 1
                                : properties.getMaxAttempts(),
                        properties.getRetrySeconds(),
                        e instanceof com.ccadro.observability.PermanentMessageException
                                ? e.getMessage()
                                : "Kafka publication failed");
            }
        }
    }
}
