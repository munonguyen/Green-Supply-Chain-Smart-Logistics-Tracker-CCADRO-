package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.ccadro.gateway.service.IdentityService;

import reactor.test.StepVerifier;

@org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PublicSurfaceFilterTest {
    @Autowired
    WebTestClient http;

    @MockitoBean
    IdentityService identity;

    @Test
    void hidesManagementAndInternalEndpointsEvenWithSpoofedAdminHeadersOrBearer() {
        for (String path : new String[] {
            "/internal/payment-evidence",
            "/api/v1/internal/commands",
            "/actuator/health",
            "/api/v1/actuator/env",
            "/v3/api-docs",
            "/swagger-ui.html",
            "/swagger-ui/index.html",
            "/services/assets/v3/api-docs",
            "/api/v1/notifications/email",
            "/api/v1/notifications/dispatch"
        }) {
            http.get()
                    .uri(path)
                    .header("Authorization", "Bearer anything")
                    .header("X-Auth-Scope", "ROLE_ADMIN")
                    .exchange()
                    .expectStatus()
                    .isNotFound()
                    .expectHeader()
                    .valueEquals("Cache-Control", "no-store");
        }
        // The boundary must cover write requests as well as normal page navigation.
        http.post().uri("/api/v1/notifications/email").exchange().expectStatus().isNotFound();
        verifyNoInteractions(identity);
    }

    @Test
    void businessApiRequiresBearerAndNeverRedirectsToHtmlLogin() {
        http.get()
                .uri("/api/v1/assets/containers")
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectHeader()
                .valueEquals("WWW-Authenticate", "Bearer realm=\"ccadro\"")
                .expectHeader()
                .doesNotExist("Location")
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo(1401);
        verifyNoInteractions(identity);
    }

    @Test
    void encodedSeparatorsAndMatrixParametersCannotBypassTheSurfaceBoundary() {
        PublicSurfaceFilter filter = new PublicSurfaceFilter();
        for (String path : new String[] {
            "/api/v1/%69nternal/commands",
            "/services%2fassets/v3/api-docs",
            "/api/v1/assets/../internal/commands",
            "/api/v1/assets;internal/vehicles",
            "/api/v1/%252e%252e/actuator/env"
        }) {
            var exchange = MockServerWebExchange.from(MockServerHttpRequest.method(HttpMethod.GET, URI.create(path))
                    .build());
            StepVerifier.create(filter.filter(exchange, ignored -> {
                        throw new AssertionError("Hidden path reached downstream: " + path);
                    }))
                    .verifyComplete();
            assertEquals(HttpStatus.NOT_FOUND, exchange.getResponse().getStatusCode());
        }
    }

    @Test
    void dedicatedLoopbackManagementListenerCanServeProbesButHostHeaderCannotBypassBoundary() {
        PublicSurfaceFilter filter = new PublicSurfaceFilter();
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "managementPort", 19099);
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "servingPort", 8888);
        var reached = new java.util.concurrent.atomic.AtomicBoolean();
        var trusted = MockServerWebExchange.from(MockServerHttpRequest.get("/actuator/health/readiness")
                .localAddress(new java.net.InetSocketAddress("127.0.0.1", 19099))
                .build());
        StepVerifier.create(filter.filter(trusted, e -> {
                    reached.set(true);
                    return reactor.core.publisher.Mono.empty();
                }))
                .verifyComplete();
        org.junit.jupiter.api.Assertions.assertTrue(reached.get());
        reached.set(false);
        var publicRequest = MockServerWebExchange.from(MockServerHttpRequest.get("/actuator/health/readiness")
                .header("Host", "127.0.0.1:19099")
                .header("X-Forwarded-Port", "19099")
                .localAddress(new java.net.InetSocketAddress("127.0.0.1", 8888))
                .build());
        StepVerifier.create(filter.filter(publicRequest, e -> {
                    reached.set(true);
                    return reactor.core.publisher.Mono.empty();
                }))
                .verifyComplete();
        org.junit.jupiter.api.Assertions.assertFalse(reached.get());
        assertEquals(HttpStatus.NOT_FOUND, publicRequest.getResponse().getStatusCode());
    }
}
