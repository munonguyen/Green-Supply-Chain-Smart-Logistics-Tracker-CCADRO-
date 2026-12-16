package com.ccadro.payment.observability;

import java.time.*;
import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.*;

@Component
public class TelemetrySources {
    private final RestClient client;
    private final String prometheus, tempo, loki;

    public TelemetrySources(
            RestClient.Builder builder,
            @Value("${ccadro.observability.prometheus-url:}") String prometheus,
            @Value("${ccadro.observability.tempo-url:}") String tempo,
            @Value("${ccadro.observability.loki-url:}") String loki) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(500);
        factory.setReadTimeout(1800);
        client = builder.clone().requestFactory(factory).build();
        this.prometheus = prometheus;
        this.tempo = tempo;
        this.loki = loki;
    }

    public Map<String, Object> latency() {
        if (prometheus.isBlank()) return unavailable("PROMETHEUS", "NOT_CONFIGURED");
        try {
            String selector = "{uri!~\"/actuator.*|/livez|/readyz|.*/stream.*|.*/observability.*\"}";
            var p95 = query("histogram_quantile(0.95,sum by(le,application)"
                    + " (rate(http_server_requests_seconds_bucket"
                    + selector
                    + "[5m])))");
            var rates = query("sum by(application) (rate(http_server_requests_seconds_count" + selector + "[5m]))");
            var errors =
                    query("sum by(application)" + " (rate(http_server_requests_seconds_count{status=~\"5..\"}[5m]))");
            Map<String, Map<String, Object>> services = new TreeMap<>();
            merge(services, p95, "p95Seconds");
            merge(services, rates, "requestsPerSecond");
            merge(services, errors, "errorsPerSecond");
            return Map.of(
                    "source",
                    "PROMETHEUS",
                    "status",
                    "AVAILABLE",
                    "windowSeconds",
                    300,
                    "observedAt",
                    Instant.now(),
                    "services",
                    services.values());
        } catch (Exception error) {
            return unavailable("PROMETHEUS", "UNAVAILABLE");
        }
    }

    private JsonNode query(String query) {
        return client.get()
                .uri(prometheus + "/api/v1/query?query={q}", query)
                .retrieve()
                .body(JsonNode.class)
                .path("data")
                .path("result");
    }

    private void merge(Map<String, Map<String, Object>> all, JsonNode rows, String key) {
        for (var row : rows) {
            String service = row.path("metric").path("application").asText();
            if (service.isBlank()) continue;
            var values = all.computeIfAbsent(service, k -> {
                var map = new LinkedHashMap<String, Object>();
                map.put("service", k);
                return map;
            });
            try {
                double value = Double.parseDouble(row.path("value").path(1).asText());
                values.put(key, Double.isFinite(value) ? value : null);
            } catch (Exception ignored) {
                values.put(key, null);
            }
        }
    }

    public Map<String, Object> trace(String id) {
        if (tempo.isBlank()) return unavailable("TEMPO", "NOT_CONFIGURED");
        try {
            var root =
                    client.get().uri(tempo + "/api/traces/{id}", id).retrieve().body(JsonNode.class);
            List<Map<String, Object>> spans = new ArrayList<>();
            var batches = root.has("batches") ? root.path("batches") : root.path("resourceSpans");
            for (var batch : batches) {
                String service = "unknown";
                for (var attr : batch.path("resource").path("attributes"))
                    if (attr.path("key").asText().equals("service.name"))
                        service = attr.path("value").path("stringValue").asText();
                var groups =
                        batch.has("scopeSpans") ? batch.path("scopeSpans") : batch.path("instrumentationLibrarySpans");
                for (var group : groups)
                    for (var span : group.path("spans")) {
                        var value = new LinkedHashMap<String, Object>();
                        long start = span.path("startTimeUnixNano").asLong();
                        long end = span.path("endTimeUnixNano").asLong();
                        value.put("service", service);
                        value.put("name", span.path("name").asText());
                        value.put("spanId", hex(span.path("spanId").asText()));
                        value.put("parentSpanId", hex(span.path("parentSpanId").asText()));
                        value.put("startTimeNs", Long.toString(start));
                        value.put("durationMs", Math.max(0, (end - start) / 1000000.0));
                        value.put(
                                "error",
                                span.path("status").path("code").asInt() == 2
                                        || span.path("status")
                                                .path("code")
                                                .asText()
                                                .equals("STATUS_CODE_ERROR"));
                        spans.add(value);
                    }
            }
            spans.sort(Comparator.comparingLong(
                    v -> Long.parseLong(v.get("startTimeNs").toString())));
            return Map.of("source", "TEMPO", "status", "AVAILABLE", "spans", spans);
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound absent) {
            return Map.of("source", "TEMPO", "status", "NOT_FOUND", "spans", List.of());
        } catch (Exception error) {
            return unavailable("TEMPO", "UNAVAILABLE");
        }
    }

    private String hex(String value) {
        if (value.isBlank() || value.matches("[a-fA-F0-9]+")) return value.toLowerCase(Locale.ROOT);
        try {
            return HexFormat.of().formatHex(Base64.getDecoder().decode(value));
        } catch (Exception ignored) {
            return "";
        }
    }

    public Map<String, Object> logs(String id) {
        if (loki.isBlank()) return unavailable("LOKI", "NOT_CONFIGURED");
        try {
            String query = "{job=\"verdant\"} | json | traceId=\"" + id + "\"";
            var root = client.get()
                    .uri(
                            loki + "/loki/api/v1/query_range?query={q}&limit=200&direction=forward&start={start}",
                            query,
                            Long.toString(
                                    Instant.now().minus(Duration.ofHours(24)).getEpochSecond() * 1000000000L))
                    .retrieve()
                    .body(JsonNode.class);
            List<Map<String, Object>> entries = new ArrayList<>();
            var mapper = new ObjectMapper();
            for (var stream : root.path("data").path("result"))
                for (var value : stream.path("values")) {
                    try {
                        var log = mapper.readTree(value.path(1).asText());
                        entries.add(Map.of(
                                "timestamp",
                                log.path("timestamp").asText(),
                                "service",
                                log.path("service").asText(),
                                "level",
                                log.path("level").asText(),
                                "message",
                                com.ccadro.observability.SafeJsonEncoder.redact(
                                        log.path("message").asText()),
                                "spanId",
                                log.path("spanId").asText()));
                    } catch (Exception ignored) {
                    }
                }
            entries.sort(Comparator.comparing(v -> v.get("timestamp").toString()));
            return Map.of("source", "LOKI", "status", "AVAILABLE", "limit", 200, "entries", entries);
        } catch (Exception error) {
            return unavailable("LOKI", "UNAVAILABLE");
        }
    }

    private Map<String, Object> unavailable(String source, String status) {
        return Map.of("source", source, "status", status, "observedAt", Instant.now());
    }
}
