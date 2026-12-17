package com.ccadro.identity.repository.adapter;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.net.URI;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class RuntimeHealthClientTest {
    private ServiceInstance instance(String uri) {
        var instance = mock(ServiceInstance.class);
        when(instance.getUri()).thenReturn(URI.create(uri));
        return instance;
    }

    private RuntimeHealthClient client(ExchangeFunction exchange) {
        return new RuntimeHealthClient(
                WebClient.builder().exchangeFunction(exchange).build());
    }

    private Mono<ClientResponse> response(String body) {
        return Mono.just(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .body(body)
                .build());
    }

    @Test
    void actuatorProbeIsLazyAndMakesOneExchangePerSubscription() {
        var calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            assertEquals("/actuator/health", request.url().getPath());
            return response("{\"status\":\"UP\",\"components\":{}}");
        });
        Mono<Boolean> probe = client.healthy(instance("http://service.invalid/base"), "asset-service");
        assertEquals(0, calls.get());
        StepVerifier.create(probe).expectNext(true).verifyComplete();
        StepVerifier.create(probe).expectNext(true).verifyComplete();
        assertEquals(2, calls.get());
    }

    @Test
    void gatewayProbeChecksItsPublicRouteAndResponseEnvelope() {
        var client = client(request -> {
            assertEquals("/api/v1/careers/openings", request.url().getPath());
            return response("{\"code\":1000,\"result\":[]}");
        });
        StepVerifier.create(client.healthy(instance("https://gateway.invalid/"), "api-gateway"))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    void emptyBodiesAndTransportErrorsProduceFailedProbes() {
        StepVerifier.create(
                        client(request -> response("")).healthy(instance("http://service.invalid/"), "asset-service"))
                .expectNext(false)
                .verifyComplete();
        StepVerifier.create(client(request -> Mono.error(new IllegalStateException("unreachable")))
                        .healthy(instance("http://service.invalid/"), "asset-service"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    void credentialBearingAndNonHttpTargetsNeverStartAnExchange() {
        var calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            return response("{\"status\":\"UP\"}");
        });
        for (String uri : new String[] {"file:///actuator/health", "http://user@service.invalid/", "/relative"}) {
            StepVerifier.create(client.healthy(instance(uri), "asset-service"))
                    .expectNext(false)
                    .verifyComplete();
        }
        assertEquals(0, calls.get());
    }

    @Test
    void cancellationReachesTheHttpExchange() {
        var cancelled = new AtomicBoolean();
        var client = client(request -> Mono.<ClientResponse>never().doOnCancel(() -> cancelled.set(true)));
        StepVerifier.create(client.healthy(instance("http://service.invalid/"), "asset-service"))
                .thenCancel()
                .verify();
        assertTrue(cancelled.get());
    }
}
