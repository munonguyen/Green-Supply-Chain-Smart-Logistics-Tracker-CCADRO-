package com.ccadro.payment.observability;

import java.net.URI;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import jakarta.annotation.*;

import org.springframework.core.env.Environment;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

@Component
public class RuntimeProbes {
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        var t = new Thread(r, "observability-probes");
        t.setDaemon(true);
        return t;
    });
    private final ExecutorService workers = Executors.newFixedThreadPool(12, r -> {
        var t = new Thread(r, "observability-probe-worker");
        t.setDaemon(true);
        return t;
    });
    private final RestClient client;
    private final Map<String, String> services = new LinkedHashMap<>();
    private volatile Map<String, Object> latest = Map.of("status", "WARMING_UP", "services", List.of());

    public RuntimeProbes(RestClient.Builder builder, Environment env) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(400);
        factory.setReadTimeout(700);
        client = builder.clone().requestFactory(factory).build();
        String[] names = {
            "identity-service",
            "asset-service",
            "shipment-service",
            "routing-service",
            "tracking-service",
            "carbon-service",
            "incident-service",
            "notification-service",
            "payment-service",
            "hub-shipper-service",
            "chat-service"
        };
        for (int i = 0; i < names.length; i++)
            services.put(
                    names[i],
                    env.getProperty(
                            names[i].toUpperCase(Locale.ROOT).replace('-', '_') + "_URL",
                            "http://127.0.0.1:" + (8080 + i)));
        services.put(
                "api-gateway",
                env.getProperty(
                        "API_GATEWAY_SERVICE_URL", env.getProperty("API_GATEWAY_URL", "http://127.0.0.1:8888")));
    }

    @PostConstruct
    public void start() {
        scheduler.scheduleWithFixedDelay(this::sample, 1, 15, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void close() {
        scheduler.shutdownNow();
        workers.shutdownNow();
    }

    public Map<String, Object> snapshot() {
        return latest;
    }

    private void sample() {
        try {
            var futures = new LinkedHashMap<String, CompletableFuture<Map<String, Object>>>();
            services.forEach((name, url) -> futures.put(
                    name,
                    CompletableFuture.supplyAsync(
                            () -> Map.of(
                                    "service",
                                    name,
                                    "liveness",
                                    probe(url, "/livez"),
                                    "readiness",
                                    probe(url, "/readyz"),
                                    "instanceSource",
                                    "CONFIGURED_ENDPOINT"),
                            workers)));
            CompletableFuture.allOf(futures.values().toArray(CompletableFuture[]::new))
                    .completeOnTimeout(null, 2500, TimeUnit.MILLISECONDS)
                    .join();
            List<Map<String, Object>> rows = new ArrayList<>();
            futures.forEach((name, f) -> rows.add(f.getNow(Map.of(
                    "service",
                    name,
                    "liveness",
                    "UNKNOWN",
                    "readiness",
                    "UNKNOWN",
                    "instanceSource",
                    "CONFIGURED_ENDPOINT"))));
            latest = Map.of(
                    "status",
                    "AVAILABLE",
                    "observedAt",
                    Instant.now(),
                    "refreshSeconds",
                    15,
                    "services",
                    rows,
                    "scope",
                    "Configured endpoints; this is not a cluster-wide instance inventory");
        } catch (Exception error) {
            latest = Map.of("status", "UNAVAILABLE", "observedAt", Instant.now(), "services", List.of());
        }
    }

    private String probe(String base, String path) {
        try {
            URI uri = URI.create(base);
            if (!Set.of("http", "https").contains(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getUserInfo() != null) return "INVALID_CONFIG";
            var data = client.get().uri(uri.resolve(path)).retrieve().body(Map.class);
            return data == null ? "UNKNOWN" : Objects.toString(data.get("status"), "UNKNOWN");
        } catch (HttpStatusCodeException response) {
            return response.getStatusCode().value() == 503 ? "NOT_READY" : "UNREACHABLE";
        } catch (Exception unavailable) {
            return "UNREACHABLE";
        }
    }
}
