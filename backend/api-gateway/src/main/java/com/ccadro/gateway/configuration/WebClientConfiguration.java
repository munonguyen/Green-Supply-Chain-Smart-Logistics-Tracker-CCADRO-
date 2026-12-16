package com.ccadro.gateway.configuration;

import java.net.URI;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.support.WebClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import com.ccadro.gateway.repository.IdentityClient;

import io.netty.channel.ChannelOption;
import reactor.netty.http.client.HttpClient;

@Configuration
public class WebClientConfiguration {
    @Bean
    WebClient webClient(
            @Value("${IDENTITY_SERVICE_URL:${gateway.upstreams.identity-service:http://localhost:8080}}") String target,
            WebClient.Builder builder,
            GatewayPolicy policy,
            ObjectProvider<ReactorLoadBalancerExchangeFilterFunction> loadBalancer) {
        URI uri = URI.create(target);
        boolean discovery = "lb".equals(uri.getScheme());
        if (!discovery && !List.of("http", "https").contains(uri.getScheme()))
            throw new IllegalArgumentException("Identity URL requires http, https or lb");
        WebClient.Builder configured = builder.clone()
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create()
                        .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 2000)
                        .responseTimeout(policy.getIdentityDeadline())));
        if (discovery) configured.filter(loadBalancer.getObject());
        // HTTP override always wins, even when registry fetching is enabled.
        return configured
                .baseUrl((discovery ? "http://" + uri.getAuthority() : target.replaceAll("/$", "")) + "/api/v1")
                .build();
    }

    @Bean
    CorsWebFilter corsWebFilter(GatewayPolicy policy) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(policy.getAllowedOrigins());
        cors.setAllowCredentials(true);
        cors.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept",
                "X-Requested-With",
                "X-Trace-Id",
                "traceparent",
                "tracestate",
                "Idempotency-Key",
                "Last-Event-ID",
                "X-WMS-Signature"));
        cors.setExposedHeaders(List.of(
                "X-Trace-Id",
                "Retry-After",
                "X-RateLimit-Limit",
                "X-RateLimit-Remaining",
                "X-RateLimit-Burst",
                "X-RateLimit-Window"));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return new OrderedCorsFilter(source);
    }

    static final class OrderedCorsFilter extends CorsWebFilter implements Ordered {
        OrderedCorsFilter(UrlBasedCorsConfigurationSource source) {
            super(source);
        }

        @Override
        public int getOrder() {
            return Ordered.HIGHEST_PRECEDENCE + 30;
        }
    }

    @Bean
    IdentityClient identityClient(WebClient webClient) {
        return HttpServiceProxyFactory.builderFor(WebClientAdapter.create(webClient))
                .build()
                .createClient(IdentityClient.class);
    }
}
