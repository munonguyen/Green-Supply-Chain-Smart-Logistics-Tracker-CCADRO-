package com.ccadro.gateway.configuration;

import org.springframework.cloud.gateway.filter.headers.observation.DefaultGatewayObservationConvention;
import org.springframework.cloud.gateway.filter.headers.observation.GatewayContext;
import org.springframework.cloud.gateway.filter.headers.observation.GatewayObservationConvention;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.micrometer.common.KeyValues;

@Configuration(proxyBeanMethods = false)
public class GatewayObservationConfiguration {
    @Bean
    GatewayObservationConvention safeGatewayObservations() {
        return new DefaultGatewayObservationConvention() {
            @Override
            public String getName() {
                return "gateway.upstream.requests";
            }

            @Override
            public KeyValues getHighCardinalityKeyValues(GatewayContext context) {
                // Socket tickets and legacy query credentials must never reach exported spans.
                return KeyValues.empty();
            }
        };
    }
}
