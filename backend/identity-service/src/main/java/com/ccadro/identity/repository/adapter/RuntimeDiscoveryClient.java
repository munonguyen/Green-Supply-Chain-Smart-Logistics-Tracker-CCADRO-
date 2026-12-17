package com.ccadro.identity.repository.adapter;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;

/** The synchronous discovery SDK is isolated from HTTP event-loop threads. */
@Repository
public class RuntimeDiscoveryClient {
    private final DiscoveryClient client;
    private final Scheduler scheduler;

    public RuntimeDiscoveryClient(DiscoveryClient client, @Qualifier("runtimeDiscoveryScheduler") Scheduler scheduler) {
        this.client = client;
        this.scheduler = scheduler;
    }

    public Mono<List<ServiceInstance>> instances(String serviceId) {
        return Mono.fromCallable(() -> client.getInstances(serviceId))
                .subscribeOn(scheduler)
                .defaultIfEmpty(List.of());
    }
}
