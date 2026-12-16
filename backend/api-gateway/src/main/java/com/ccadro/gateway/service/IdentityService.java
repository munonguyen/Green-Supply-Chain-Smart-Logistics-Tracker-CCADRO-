package com.ccadro.gateway.service;

import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreakerFactory;
import org.springframework.stereotype.Service;

import com.ccadro.gateway.configuration.GatewayPolicy;
import com.ccadro.gateway.dto.ApiResponse;
import com.ccadro.gateway.dto.response.IntrospectResponse;
import com.ccadro.gateway.mapper.IdentityRequestMapper;
import com.ccadro.gateway.repository.IdentityClient;

import reactor.core.publisher.Mono;

@Service
@lombok.RequiredArgsConstructor
public class IdentityService {
    private final IdentityClient client;
    private final IdentityRequestMapper mapper;
    private final ReactiveCircuitBreakerFactory<?, ?> breakers;
    private final GatewayPolicy policy;

    public Mono<ApiResponse<IntrospectResponse>> introspect(String token) {
        return breakers.create("identity-introspection")
                .run(Mono.defer(() -> client.introspect(mapper.introspect(token)))
                        .onErrorResume(
                                org.springframework.web.reactive.function.client.WebClientResponseException.class,
                                error -> {
                                    if (error.getStatusCode().value() == 401
                                            || error.getStatusCode().value() == 403)
                                        return Mono.just(ApiResponse.<IntrospectResponse>builder()
                                                .result(IntrospectResponse.builder()
                                                        .valid(false)
                                                        .build())
                                                .build());
                                    return Mono.error(error);
                                })
                        .timeout(policy.getIdentityDeadline()));
    }
}
