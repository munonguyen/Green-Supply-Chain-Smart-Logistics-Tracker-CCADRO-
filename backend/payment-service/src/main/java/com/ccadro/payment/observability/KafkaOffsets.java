package com.ccadro.payment.observability;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import jakarta.annotation.*;

import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class KafkaOffsets {
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        var t = new Thread(r, "observability-kafka-offsets");
        t.setDaemon(true);
        return t;
    });
    private final boolean enabled;
    private final Map<String, Object> adminConfig;
    private final java.util.function.Function<Map<String, Object>, Admin> adminFactory;
    private final Map<String, List<String>> groups = new LinkedHashMap<>();
    private volatile Map<String, Object> latest = Map.of("status", "WARMING_UP", "partitions", List.of());

    @org.springframework.beans.factory.annotation.Autowired
    public KafkaOffsets(KafkaProperties properties, Environment env) {
        this(properties, env, Admin::create);
    }

    KafkaOffsets(
            KafkaProperties properties,
            Environment env,
            java.util.function.Function<Map<String, Object>, Admin> adminFactory) {
        this.adminFactory = adminFactory;
        enabled = env.getProperty("ccadro.evidence.kafka-enabled", Boolean.class, true);
        var config = new HashMap<String, Object>(properties.buildAdminProperties());
        config.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, 1500);
        config.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, 2000);
        // A monitoring probe has a short-lived client; reconnect on the next sample,
        // without keeping a bootstrap recovery loop alive between samples.
        config.put("metadata.recovery.strategy", "none");
        adminConfig = Map.copyOf(config);
        if (!enabled) latest = Map.of("status", "DISABLED", "partitions", List.of());
        groups.put(
                env.getProperty("ccadro.observability.notification-group", "notification-service-group"),
                List.of(env.getProperty("ccadro.evidence.kafka-topic", "ccadro.payment.evidence.v1")));
        groups.put(
                env.getProperty("spring.application.name", "payment-service") + "-email-status",
                List.of(env.getProperty("ccadro.evidence.email-status-topic", "ccadro.payment.email.status.v1")));
    }

    @PostConstruct
    public void start() {
        if (enabled) worker.scheduleWithFixedDelay(this::sample, 2, 15, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void close() {
        worker.shutdownNow();
    }

    public Map<String, Object> snapshot() {
        return latest;
    }

    void sample() {
        if (!enabled) return;
        Admin admin = null;
        List<Map<String, Object>> rows = new ArrayList<>();
        try {
            admin = adminFactory.apply(adminConfig);
            for (var group : groups.entrySet()) {
                var descriptions =
                        admin.describeTopics(group.getValue()).allTopicNames().get(2, TimeUnit.SECONDS);
                Map<TopicPartition, OffsetSpec> ends = new HashMap<>();
                descriptions.forEach((topic, description) -> description
                        .partitions()
                        .forEach(partition ->
                                ends.put(new TopicPartition(topic, partition.partition()), OffsetSpec.latest())));
                var committed = admin.listConsumerGroupOffsets(group.getKey())
                        .partitionsToOffsetAndMetadata()
                        .get(2, TimeUnit.SECONDS);
                var offsets = admin.listOffsets(ends).all().get(2, TimeUnit.SECONDS);
                for (var item : offsets.entrySet()) {
                    OffsetAndMetadata at = committed.get(item.getKey());
                    long end = item.getValue().offset();
                    var row = new LinkedHashMap<String, Object>();
                    row.put("group", group.getKey());
                    row.put("topic", item.getKey().topic());
                    row.put("partition", item.getKey().partition());
                    row.put("logEndOffset", end);
                    row.put("committedOffset", at == null ? null : at.offset());
                    row.put("lag", at == null ? null : Math.max(0, end - at.offset()));
                    row.put(
                            "status",
                            at == null
                                    ? "NO_COMMITTED_OFFSET"
                                    : at.offset() > end ? "OFFSET_OUT_OF_RANGE" : "AVAILABLE");
                    rows.add(row);
                }
            }
            latest = Map.of("status", "AVAILABLE", "observedAt", Instant.now(), "partitions", rows);
        } catch (Exception unavailable) {
            if (unavailable instanceof InterruptedException)
                Thread.currentThread().interrupt();
            latest = Map.of("status", "UNAVAILABLE", "observedAt", Instant.now(), "partitions", rows);
        } finally {
            if (admin != null) admin.close(Duration.ofMillis(500));
        }
    }
}
