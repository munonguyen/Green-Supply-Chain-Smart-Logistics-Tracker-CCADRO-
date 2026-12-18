package com.ccadro.gateway.configuration;

import java.net.URI;
import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.*;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;

/** A cold discovery client cannot serve authenticated requests; warm caches can continue. */
@Component("identityDiscovery")
public final class DiscoveryReadiness implements ReactiveHealthIndicator {
    private final ObjectProvider<ReactiveDiscoveryClient> discovery;
    private final URI target;

    public DiscoveryReadiness(
            ObjectProvider<ReactiveDiscoveryClient> discovery,
            @Value("${IDENTITY_SERVICE_URL:${gateway.upstreams.identity-service:http://localhost:8080}}")
                    String target) {
        this.discovery = discovery;
        this.target = URI.create(target);
    }

    @Override
    public Mono<Health> health() {
        if (!"lb".equals(target.getScheme())) return Mono.just(Health.up().build());
        var client = discovery.getIfAvailable();
        if (client == null) return Mono.just(Health.down().build());
        return client.getInstances(target.getHost())
                .hasElements()
                .map(present -> present ? Health.up().build() : Health.down().build())
                .timeout(Duration.ofSeconds(2))
                .onErrorReturn(Health.down().build());
    }
}
