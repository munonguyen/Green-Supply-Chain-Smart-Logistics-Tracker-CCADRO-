package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

import com.ccadro.identity.repository.adapter.RuntimeDiscoveryClient;
import com.ccadro.identity.repository.adapter.RuntimeHealthClient;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

class SystemHealthServiceTest {
    private final DiscoveryClient discovery = mock(DiscoveryClient.class);
    private final RuntimeHealthClient client = mock(RuntimeHealthClient.class);
    private final SystemHealthService service =
            new SystemHealthService(new RuntimeDiscoveryClient(discovery, Schedulers.immediate()), client);

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(Map<String, Object> report) {
        return (List<Map<String, Object>>) report.get("services");
    }

    @Test
    void discoveryRunsOnlyOnSubscriptionAndMissingServicesKeepTheExistingOrder() {
        when(discovery.getInstances(anyString())).thenReturn(List.of());
        var report = service.health();
        verifyNoInteractions(discovery, client);
        StepVerifier.create(report)
                .assertNext(value -> {
                    assertEquals(12, value.get("expectedServiceCount"));
                    assertEquals(12L, value.get("notRegisteredServiceCount"));
                    assertEquals("api-gateway", rows(value).get(0).get("serviceId"));
                    assertEquals("chat-service", rows(value).get(11).get("serviceId"));
                    assertNotNull(value.get("checkedAt"));
                })
                .verifyComplete();
        verifyNoInteractions(client);
    }

    @Test
    void instancesProduceUpDegradedAndDownWithoutExposingProviderPayloads() {
        var up = mock(ServiceInstance.class);
        var down = mock(ServiceInstance.class);
        when(discovery.getInstances(anyString())).thenReturn(List.of());
        when(discovery.getInstances("api-gateway")).thenReturn(List.of(up, down));
        when(discovery.getInstances("identity-service")).thenReturn(List.of(down));
        when(discovery.getInstances("asset-service")).thenReturn(List.of(up));
        when(client.healthy(eq(up), anyString())).thenReturn(Mono.just(true));
        when(client.healthy(eq(down), anyString())).thenReturn(Mono.just(false));
        StepVerifier.create(service.health())
                .assertNext(value -> {
                    assertEquals("DEGRADED", rows(value).get(0).get("status"));
                    assertEquals(1, rows(value).get(0).get("healthyInstances"));
                    assertEquals("DOWN", rows(value).get(1).get("status"));
                    assertEquals("UP", rows(value).get(2).get("status"));
                    assertEquals(1L, value.get("healthyServiceCount"));
                    assertEquals(9L, value.get("notRegisteredServiceCount"));
                })
                .verifyComplete();
    }

    @Test
    void oneDiscoveryFailureDoesNotFailTheWholeReport() {
        when(discovery.getInstances(anyString())).thenReturn(List.of());
        when(discovery.getInstances("identity-service")).thenThrow(new IllegalStateException("registry unavailable"));
        StepVerifier.create(service.health())
                .assertNext(value -> {
                    assertEquals(12, rows(value).size());
                    assertEquals("CHECK_FAILED", rows(value).get(1).get("status"));
                    assertEquals(11L, value.get("notRegisteredServiceCount"));
                })
                .verifyComplete();
    }

    @Test
    void slowProbesShareTheDeadlineAndAreCancelled() {
        var instance = mock(ServiceInstance.class);
        var cancelled = new AtomicInteger();
        when(discovery.getInstances(anyString())).thenReturn(List.of(instance));
        when(client.healthy(eq(instance), anyString()))
                .thenAnswer(inv -> Mono.<Boolean>never().doOnCancel(cancelled::incrementAndGet));
        StepVerifier.withVirtualTime(service::health)
                .thenAwait(Duration.ofSeconds(3))
                .assertNext(value -> {
                    assertEquals(12, rows(value).size());
                    assertTrue(rows(value).stream().allMatch(row -> "CHECK_TIMEOUT".equals(row.get("status"))));
                })
                .expectComplete()
                .verify(Duration.ofSeconds(5));
        assertEquals(12, cancelled.get());
    }
}
