package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.net.InetSocketAddress;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;

import com.sun.net.httpserver.HttpServer;

class WebClientTargetTest {
    @Test
    void explicitHttpOverrideDoesNotPassLiteralHostToDiscovery() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/health", e -> {
            byte[] b = "override".getBytes();
            e.sendResponseHeaders(200, b.length);
            e.getResponseBody().write(b);
            e.close();
        });
        server.start();
        try {
            @SuppressWarnings("unchecked")
            ObjectProvider<ReactorLoadBalancerExchangeFilterFunction> provider = mock(ObjectProvider.class);
            var web = new WebClientConfiguration()
                    .webClient(
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            WebClient.builder(),
                            new GatewayPolicy(),
                            provider);
            assertEquals(
                    "override",
                    web.get()
                            .uri("/health")
                            .retrieve()
                            .bodyToMono(String.class)
                            .block(java.time.Duration.ofSeconds(5)));
            verifyNoInteractions(provider);
        } finally {
            server.stop(0);
        }
    }
}
