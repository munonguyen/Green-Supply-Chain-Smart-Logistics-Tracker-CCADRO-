package com.ccadro.identity.repository.adapter;

import java.net.URI;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

/** Bounded, cancellable HTTP probes. Provider payloads never escape into the public health report. */
@Repository
public class RuntimeHealthClient {
    private static final ParameterizedTypeReference<Map<String, Object>> PAYLOAD =
            new ParameterizedTypeReference<>() {};
    private final WebClient client;

    public RuntimeHealthClient(@Qualifier("runtimeHealthWebClient") WebClient client) {
        this.client = client;
    }

    public Mono<Boolean> healthy(ServiceInstance instance, String serviceId) {
        return Mono.defer(() -> {
                    URI base = instance.getUri();
                    if (base == null
                            || base.getHost() == null
                            || base.getUserInfo() != null
                            || !("http".equalsIgnoreCase(base.getScheme())
                                    || "https".equalsIgnoreCase(base.getScheme()))) {
                        return Mono.just(false);
                    }
                    boolean gateway = "api-gateway".equals(serviceId);
                    URI uri = base.resolve(gateway ? "/api/v1/careers/openings" : "/actuator/health");
                    return client.get()
                            .uri(uri)
                            .retrieve()
                            .bodyToMono(PAYLOAD)
                            .map(payload -> gateway
                                    ? Integer.valueOf(1000).equals(payload.get("code"))
                                    : "UP".equalsIgnoreCase(String.valueOf(payload.get("status"))))
                            .defaultIfEmpty(false);
                })
                .onErrorReturn(false);
    }
}
