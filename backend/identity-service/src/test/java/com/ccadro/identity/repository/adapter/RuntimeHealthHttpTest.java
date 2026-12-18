package com.ccadro.identity.repository.adapter;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.web.reactive.function.client.WebClient;

import com.ccadro.identity.configuration.RuntimeHealthConfiguration;
import com.sun.net.httpserver.HttpServer;

import reactor.test.StepVerifier;

class RuntimeHealthHttpTest {
    @Test
    void configuredClientProbesRealHttpResponsesForActuatorAndGateway() throws Exception {
        var calls = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            String body = exchange.getRequestURI().getPath().equals("/actuator/health")
                    ? "{\"status\":\"UP\",\"components\":{}}"
                    : "{\"code\":1000,\"result\":[]}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(WebClient.Builder.class, WebClient::builder);
            context.register(RuntimeHealthConfiguration.class, RuntimeHealthClient.class);
            context.refresh();
            var client = context.getBean(RuntimeHealthClient.class);
            var instance = new DefaultServiceInstance(
                    "fixture", "fixture", "127.0.0.1", server.getAddress().getPort(), false);
            StepVerifier.create(client.healthy(instance, "asset-service"))
                    .expectNext(true)
                    .verifyComplete();
            StepVerifier.create(client.healthy(instance, "api-gateway"))
                    .expectNext(true)
                    .verifyComplete();
            assertEquals(2, calls.get());
        } finally {
            server.stop(0);
        }
    }
}
