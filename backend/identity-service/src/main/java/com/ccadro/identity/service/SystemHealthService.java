package com.ccadro.identity.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.stereotype.Service;

import com.ccadro.identity.repository.adapter.RuntimeDiscoveryClient;
import com.ccadro.identity.repository.adapter.RuntimeHealthClient;

import lombok.RequiredArgsConstructor;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class SystemHealthService {
    private static final List<String> EXPECTED_SERVICES = List.of(
            "api-gateway",
            "identity-service",
            "asset-service",
            "shipment-service",
            "routing-service",
            "tracking-service",
            "carbon-service",
            "incident-service",
            "payment-service",
            "notification-service",
            "hub-shipper-service",
            "chat-service");
    private static final Duration DEADLINE = Duration.ofSeconds(3);
    private final RuntimeDiscoveryClient discoveryClient;
    private final RuntimeHealthClient healthClient;

    public Mono<Map<String, Object>> health() {
        return Mono.defer(() -> {
            Instant checkedAt = Instant.now();
            return Flux.fromIterable(EXPECTED_SERVICES)
                    .flatMapSequential(this::probeService, EXPECTED_SERVICES.size())
                    .collectList()
                    .map(services -> summary(checkedAt, services));
        });
    }

    private Mono<Map<String, Object>> probeService(String serviceId) {
        return discoveryClient
                .instances(serviceId)
                .flatMap(instances -> probeInstances(serviceId, instances))
                .timeout(DEADLINE, Mono.fromSupplier(() -> status(serviceId, "CHECK_TIMEOUT", 0, 0)))
                .onErrorReturn(status(serviceId, "CHECK_FAILED", 0, 0));
    }

    private Mono<Map<String, Object>> probeInstances(String serviceId, List<ServiceInstance> instances) {
        if (instances.isEmpty()) return Mono.just(status(serviceId, "NOT_REGISTERED", 0, 0));
        return Flux.fromIterable(instances)
                .flatMap(instance -> healthClient.healthy(instance, serviceId), 2)
                .filter(Boolean.TRUE::equals)
                .count()
                .map(healthy -> status(
                        serviceId,
                        healthy == instances.size() ? "UP" : healthy > 0 ? "DEGRADED" : "DOWN",
                        instances.size(),
                        healthy));
    }

    private Map<String, Object> status(String serviceId, String status, int instances, long healthy) {
        return Map.of(
                "serviceId",
                serviceId,
                "status",
                status,
                "instances",
                instances,
                "healthyInstances",
                Math.toIntExact(healthy));
    }

    private Map<String, Object> summary(Instant checkedAt, List<Map<String, Object>> services) {
        var result = new LinkedHashMap<String, Object>();
        result.put("checkedAt", checkedAt.toString());
        result.put("expectedServiceCount", EXPECTED_SERVICES.size());
        result.put(
                "healthyServiceCount",
                services.stream().filter(s -> "UP".equals(s.get("status"))).count());
        result.put(
                "notRegisteredServiceCount",
                services.stream()
                        .filter(s -> "NOT_REGISTERED".equals(s.get("status")))
                        .count());
        result.put("services", services);
        result.put("scope", "runtime registry and actuator health only; data completeness is reported separately");
        return result;
    }
}
