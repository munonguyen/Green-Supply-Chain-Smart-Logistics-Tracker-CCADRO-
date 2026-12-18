package com.ccadro.security;

import org.springframework.web.client.RestClient;

/** Used only for fixed, configured peer-service URLs; never for a user supplied/provider URL. */
public class InternalRestClientFactory {
    private final String token;

    public InternalRestClientFactory(String token) {
        this.token = token;
    }

    public RestClient.Builder builder(String baseUrl) {
        RestClient.Builder builder = RestClient.builder().baseUrl(baseUrl);
        if (!token.isBlank()) builder.defaultHeader("X-Internal-Token", token);
        return builder;
    }
}
