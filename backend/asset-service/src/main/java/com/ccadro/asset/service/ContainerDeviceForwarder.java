package com.ccadro.asset.service;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import com.ccadro.asset.repository.custom.ContainerDeviceForwarderRepositoryCustom;
import com.ccadro.security.InternalRestClientFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class ContainerDeviceForwarder {
    private final ContainerDeviceForwarderRepositoryCustom queries;

    @Configuration
    @EnableScheduling
    static class Scheduling {}

    private final TransactionTemplate transaction;
    private final RestClient tracking;
    private final ObjectMapper json;
    private final int batchSize;

    public ContainerDeviceForwarder(
            ContainerDeviceForwarderRepositoryCustom queries,
            PlatformTransactionManager manager,
            ObjectMapper json,
            @Value("${services.tracking.url:http://127.0.0.1:8084}") String trackingUrl,
            @Value("${ccadro.device.forward-batch-size:32}") int batchSize,
            InternalRestClientFactory internalClients) {
        this.queries = queries;
        this.batchSize = Math.max(1, batchSize);
        this.json = json;
        this.transaction = new TransactionTemplate(manager);
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1000);
        factory.setReadTimeout(3000);
        this.tracking =
                internalClients.builder(trackingUrl).requestFactory(factory).build();
    }

    @Scheduled(fixedDelayString = "${ccadro.device.forward-delay-ms:1000}")
    public void forward() {
        for (int index = 0; index < batchSize; index++) {
            Boolean found = transaction.execute(status -> next());
            if (!Boolean.TRUE.equals(found)) break;
        }
    }

    private Boolean next() {
        var packets = queries.findContainerDevicePacket();
        if (packets.isEmpty()) return false;
        var packet = packets.get(0);
        Object id = packet.get("event_id");
        boolean eligible = Boolean.TRUE.equals(queries.existsTrip(
                packet.get("trip_id"),
                packet.get("vehicle_id"),
                packet.get("route_version_id"),
                packet.get("container_code"),
                packet.get("device_id"),
                packet.get("received_at"),
                packet.get("observed_at")));
        if (!eligible) {
            queries.updateContainerDevicePacket(id);
            return true;
        }
        int attempts = ((Number) packet.get("attempts")).intValue() + 1;
        try {
            var source = json.readTree(packet.get("payload").toString());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("externalEventId", id);
            body.put("routeVersionId", packet.get("route_version_id"));
            body.put("tripId", packet.get("trip_id"));
            body.put("vehicleId", packet.get("vehicle_id"));
            body.put("timestamp", source.get("observedAt").asText());
            body.put("latitude", source.get("latitude").decimalValue());
            body.put("longitude", source.get("longitude").decimalValue());
            body.put("speedKmh", source.get("speedKmh").decimalValue());
            body.put(
                    "rawPayload",
                    json.writeValueAsString(Map.of("source", "DEVICE_HTTP", "deviceId", packet.get("device_id"))));
            Map<?, ?> response = tracking.post()
                    .uri("/api/v1/tracking/telemetry")
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (response == null || !Integer.valueOf(1000).equals(response.get("code")))
                throw new IllegalStateException();
            queries.updateContainerDevicePacketForNext(attempts, id);
        } catch (Exception error) {
            // Retry with the same externalEventId; Tracking deduplicates ambiguous responses.
            queries.schedulePacketRetry(attempts >= 10 ? "FAILED" : "RETRYING", attempts, id);
        }
        return true;
    }
}
