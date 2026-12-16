package com.ccadro.routing.repository.httpclient;

import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

import feign.RequestInterceptor;

/** Feign-local configuration, deliberately not component-scanned into provider clients. */
public class ShipmentPeerConfiguration {
    @Bean
    RequestInterceptor shipmentPeerCredential(Environment environment) {
        String token =
                environment.getProperty("ccadro.internal-token", environment.getProperty("CCADRO_INTERNAL_TOKEN", ""));
        return request -> {
            if (!token.isBlank()) request.header("X-Internal-Token", token);
        };
    }
}
