package com.ccadro.shipment.saga;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.ccadro.messaging.JdbcRelayQueue;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Shipment owns only dispatch events. PUBLISHED here means HTTP notification accepted. */
@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxRelayScheduler {
    private final JdbcRelayQueue queue;

    @Value("${services.notification.url:http://localhost:8087}")
    private String notificationServiceUrl = "http://localhost:8087";

    @Value("${ccadro.outbox.relay-enabled:true}")
    private boolean relayEnabled = true;

    @Value("${ccadro.internal-token:${CCADRO_INTERNAL_TOKEN:}}")
    private String internalToken = "";

    @Scheduled(fixedDelayString = "${ccadro.outbox.poll-interval-ms:15000}")
    public void processPendingOutboxEvents() {
        if (!relayEnabled) return;
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);
        var client = RestClient.builder()
                .baseUrl(notificationServiceUrl)
                .requestFactory(factory)
                .build();
        for (var claim : queue.claim(JdbcRelayQueue.Queue.SHIPMENT)) {
            var row = claim.row();
            try {
                boolean compensated = "SAGA_COMPENSATED".equals(row.get("event_type"));
                client.post()
                        .uri("/api/v1/notifications/dispatch")
                        .header("X-Internal-Token", internalToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "eventId",
                                claim.id().toString(),
                                "eventType",
                                row.get("event_type"),
                                "severity",
                                compensated ? "CRITICAL" : "INFO",
                                "sourceService",
                                "shipment-service",
                                "targetRole",
                                "OPERATOR",
                                "referenceId",
                                row.get("aggregate_id"),
                                "title",
                                compensated ? "Điều phối cần kiểm tra" : "Đơn vận tải đã xuất bến",
                                "message",
                                "Sự kiện " + row.get("event_type"),
                                "metadataJson",
                                row.get("payload_json").toString()))
                        .retrieve()
                        .toBodilessEntity();
                queue.complete(claim, () -> {});
            } catch (Exception error) {
                queue.fail(claim, 5, 60, "Notification delivery unavailable");
                log.warn(
                        "event=outbox.shipment.failed event_id={} error_type={}",
                        claim.id(),
                        error.getClass().getSimpleName());
            }
        }
    }
}
