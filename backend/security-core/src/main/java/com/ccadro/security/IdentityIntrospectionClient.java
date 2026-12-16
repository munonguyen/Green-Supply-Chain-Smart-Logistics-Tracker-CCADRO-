package com.ccadro.security;

import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

public class IdentityIntrospectionClient {
    private final RestClient client;

    public IdentityIntrospectionClient(RestClient client) {
        this.client = client;
    }

    public Claims introspect(String token) {
        Envelope response = client.post()
                .uri("/api/v1/auth/introspect")
                .body(new TokenRequest(token))
                .retrieve()
                .body(Envelope.class);
        return response == null ? null : response.result();
    }

    private record TokenRequest(String token) {
        @Override
        public String toString() {
            return "TokenRequest[redacted]";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Envelope(int code, Claims result) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Claims(
            boolean valid,
            String username,
            String scope,
            String email,
            String customerId,
            String assignedHubCode,
            String assignedShipperCode,
            String sessionId) {}
}
