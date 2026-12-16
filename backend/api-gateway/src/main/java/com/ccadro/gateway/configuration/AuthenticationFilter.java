package com.ccadro.gateway.configuration;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.server.ServerWebExchange;

import com.ccadro.gateway.dto.ApiResponse;
import com.ccadro.gateway.dto.response.IntrospectResponse;
import com.ccadro.gateway.service.IdentityService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;

import reactor.core.publisher.Mono;

@Component
@Slf4j
@FieldDefaults(level = AccessLevel.PACKAGE, makeFinal = true)
public class AuthenticationFilter implements GlobalFilter, Ordered {
    private static final String JTI_BLACKLIST_PREFIX = "ccadro:auth:bl:jti:";
    private static final String SESSION_REVOKED_PREFIX = "ccadro:auth:session:revoked:";
    private static final String USER_REVOKED_BEFORE_PREFIX = "ccadro:auth:revoked_before:";

    IdentityService identityService;
    ObjectMapper objectMapper;
    ReactiveStringRedisTemplate reactiveRedisTemplate;

    public AuthenticationFilter(IdentityService identityService, ObjectMapper objectMapper) {
        this(identityService, objectMapper, null);
    }

    @Autowired
    public AuthenticationFilter(
            IdentityService identityService,
            ObjectMapper objectMapper,
            @Autowired(required = false) ReactiveStringRedisTemplate reactiveRedisTemplate) {
        this.identityService = identityService;
        this.objectMapper = objectMapper;
        this.reactiveRedisTemplate = reactiveRedisTemplate;
    }

    @NonFinal
    String[] publicEndpoints = {
        "/assets/device-ingest/[a-zA-Z0-9_.:-]{1,100}",
        "/auth/token",
        "/auth/refresh",
        "/auth/logout",
        "/auth/register",
        "/careers/apply",
        "/payments/webhook/[^/]+"
    };

    @Value("${app.api-prefix:/api/v1}")
    @NonFinal
    String apiPrefix;

    @Value("${gateway.security.allow-query-bearer:true}")
    @NonFinal
    boolean allowQueryBearer = true;

    @Value("${gateway.security.authentication-deadline:6s}")
    @NonFinal
    java.time.Duration authenticationDeadline = java.time.Duration.ofSeconds(6);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        // Prevent client header spoofing by clearing internal identity headers on all requests
        ServerHttpRequest sanitizedRequest = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    headers.headerNames().stream()
                            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith("x-auth-"))
                            .toList()
                            .forEach(headers::remove);
                    headers.remove("X-Internal-Token");
                    headers.set("X-Auth-Transport", exchange.getAttributeOrDefault("gateway.verifiedScheme", "http"));
                    headers.set("X-Auth-Client-IP", exchange.getAttributeOrDefault(IngressProtectionFilter.PEER, ""));
                })
                .build();

        if (isPublicEndpoint(sanitizedRequest)) {
            return chain.filter(exchange.mutate().request(sanitizedRequest).build());
        }

        String path = sanitizedRequest.getURI().getPath();
        String token = null;
        List<String> authHeader = sanitizedRequest.getHeaders().get(HttpHeaders.AUTHORIZATION);
        if (!CollectionUtils.isEmpty(authHeader)) {
            if (authHeader.size() != 1 || !authHeader.get(0).regionMatches(true, 0, "Bearer ", 0, 7)) {
                return unauthenticated(exchange.getResponse());
            }
            token = authHeader.get(0).substring(7).trim();
        } else if (path.equals(apiPrefix + "/notifications/stream")
                || path.equals(apiPrefix + "/tracking/stream")
                || path.equals(apiPrefix + "/hub-shipper/stream")) {
            // Browser EventSource cannot set Authorization headers, so SSE stream allows ?token=<jwt>
            String queryToken = sanitizedRequest.getQueryParams().getFirst("token");
            if (allowQueryBearer && queryToken != null && !queryToken.isBlank()) {
                token = queryToken.trim();
            }
        }
        if (token == null || token.isBlank()) {
            return unauthenticated(exchange.getResponse());
        }

        final String rawToken = token;
        // Resolve only authentication here. Downstream failures must propagate unchanged.
        return isRevokedInRedis(rawToken)
                .flatMap(revoked -> Boolean.TRUE.equals(revoked)
                        ? Mono.just(new AuthenticationDecision(null, HttpStatus.UNAUTHORIZED))
                        : identityService
                                .introspect(rawToken)
                                .map(result -> new AuthenticationDecision(result.getResult(), null))
                                .switchIfEmpty(Mono.error(new IllegalStateException("Empty identity response"))))
                .timeout(authenticationDeadline)
                .onErrorResume(
                        org.springframework.web.reactive.function.client.WebClientResponseException.Unauthorized.class,
                        error -> Mono.just(new AuthenticationDecision(null, HttpStatus.UNAUTHORIZED)))
                .onErrorResume(error -> Mono.just(new AuthenticationDecision(null, HttpStatus.SERVICE_UNAVAILABLE)))
                .flatMap(decision -> {
                    if (decision.error() == HttpStatus.SERVICE_UNAVAILABLE) return unavailable(exchange.getResponse());
                    IntrospectResponse claims = decision.claims();
                    if (decision.error() != null || claims == null || !claims.isValid())
                        return unauthenticated(exchange.getResponse());
                    if (!isAuthorized(path, sanitizedRequest.getMethod(), claims.getScope(), claims.getCustomerId()))
                        return forbidden(exchange.getResponse());
                    ServerHttpRequest authenticatedRequest = sanitizedRequest
                            .mutate()
                            .headers(headers -> headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + rawToken))
                            .header("X-Auth-Email", claims.getEmail() != null ? claims.getEmail() : "")
                            .header("X-Auth-Username", claims.getUsername() != null ? claims.getUsername() : "")
                            .header("X-Auth-Scope", claims.getScope() != null ? claims.getScope() : "")
                            .header(
                                    "X-Auth-Hub-Code",
                                    claims.getAssignedHubCode() != null ? claims.getAssignedHubCode() : "")
                            .header(
                                    "X-Auth-Shipper-Code",
                                    claims.getAssignedShipperCode() != null ? claims.getAssignedShipperCode() : "")
                            .header("X-Auth-Customer-Id", claims.getCustomerId() != null ? claims.getCustomerId() : "")
                            .header("X-Auth-Session-Id", claims.getSessionId() != null ? claims.getSessionId() : "")
                            .build();
                    return chain.filter(
                            exchange.mutate().request(authenticatedRequest).build());
                });
    }

    private record AuthenticationDecision(IntrospectResponse claims, HttpStatus error) {}

    private Mono<Void> unavailable(ServerHttpResponse response) {
        response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        response.getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getHeaders().set(HttpHeaders.RETRY_AFTER, "5");
        return response.setComplete();
    }

    /**
     * Kiểm tra nhanh O(1) trên Redis trước khi forward sang Identity Service: 1) JTI có nằm trong
     * Redis Blacklist không 2) Session ID (sid) đã bị thu hồi chưa 3) User đã đổi mật khẩu /
     * logout-all sau thời điểm phát hành JWT (iat) chưa
     */
    private Mono<Boolean> isRevokedInRedis(String token) {
        if (reactiveRedisTemplate == null || token == null || token.isBlank()) {
            return Mono.just(false);
        }
        JwtPayloadPeek peek = peekJwtPayload(token);
        if (peek == null) {
            return Mono.just(false);
        }

        Mono<Boolean> jtiCheck = (peek.jti != null && !peek.jti.isBlank())
                ? reactiveRedisTemplate.hasKey(JTI_BLACKLIST_PREFIX + peek.jti)
                : Mono.just(false);

        Mono<Boolean> sidCheck = (peek.sid != null && !peek.sid.isBlank())
                ? reactiveRedisTemplate.hasKey(SESSION_REVOKED_PREFIX + peek.sid)
                : Mono.just(false);

        Mono<Boolean> userRevokedCheck = (peek.sub != null && !peek.sub.isBlank() && peek.iatSec > 0)
                ? reactiveRedisTemplate
                        .opsForValue()
                        .get(USER_REVOKED_BEFORE_PREFIX
                                + peek.sub.toLowerCase(Locale.ROOT).trim())
                        .map(val -> {
                            try {
                                return peek.iatSec < Long.parseLong(val.trim());
                            } catch (NumberFormatException invalidState) {
                                throw new IllegalStateException("Invalid revocation state");
                            }
                        })
                        .defaultIfEmpty(false)
                : Mono.just(false);

        return Mono.zip(jtiCheck, sidCheck, userRevokedCheck)
                .map(tuple -> Boolean.TRUE.equals(tuple.getT1())
                        || Boolean.TRUE.equals(tuple.getT2())
                        || Boolean.TRUE.equals(tuple.getT3()));
    }

    private JwtPayloadPeek peekJwtPayload(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) return null;
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode node = objectMapper.readTree(new String(decoded, StandardCharsets.UTF_8));
            String jti = node.hasNonNull("jti") ? node.get("jti").asText() : null;
            String sid = node.hasNonNull("sid") ? node.get("sid").asText() : null;
            String sub = node.hasNonNull("sub") ? node.get("sub").asText() : null;
            long iatSec = node.hasNonNull("iat") ? node.get("iat").asLong(0) : 0;
            return new JwtPayloadPeek(jti, sid, sub, iatSec);
        } catch (Exception ignored) {
            return null;
        }
    }

    private record JwtPayloadPeek(String jti, String sid, String sub, long iatSec) {}

    private boolean isAuthorized(String path, HttpMethod method, String scope, String customerId) {
        return GatewayAuthorizationPolicy.isAuthorized(apiPrefix, path, method, scope, customerId);
    }

    @Override
    public int getOrder() {
        return -100;
    }

    private boolean isPublicEndpoint(ServerHttpRequest request) {
        if (HttpMethod.OPTIONS.equals(request.getMethod())) {
            return true;
        }
        String path = request.getURI().getPath();
        // Socket.IO polling/upgrades use the short-lived ticket consumed by the Chat Service.
        if (path.startsWith(apiPrefix + "/chat/socket.io/")
                && (HttpMethod.GET.equals(request.getMethod()) || HttpMethod.POST.equals(request.getMethod()))
                && request.getQueryParams().getFirst("ticket") != null) {
            return true;
        }
        HttpMethod method = request.getMethod();
        if (path.equals(apiPrefix + "/careers/openings") || path.equals(apiPrefix + "/careers/status")) {
            return HttpMethod.GET.equals(method);
        }
        return HttpMethod.POST.equals(method)
                && Arrays.stream(publicEndpoints).anyMatch(s -> path.matches(apiPrefix + s));
    }

    Mono<Void> unauthenticated(ServerHttpResponse response) {
        ApiResponse<?> apiResponse =
                ApiResponse.builder().code(1401).message("Unauthenticated").build();

        String body;
        try {
            body = objectMapper.writeValueAsString(apiResponse);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"ccadro\"");
        response.getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

        return response.writeWith(Mono.just(response.bufferFactory().wrap(body.getBytes())));
    }

    private Mono<Void> forbidden(ServerHttpResponse response) {
        ApiResponse<?> apiResponse =
                ApiResponse.builder().code(1403).message("Forbidden").build();
        try {
            response.setStatusCode(HttpStatus.FORBIDDEN);
            response.getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-store");
            response.getHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
            return response.writeWith(
                    Mono.just(response.bufferFactory().wrap(objectMapper.writeValueAsBytes(apiResponse))));
        } catch (JsonProcessingException e) {
            return Mono.error(e);
        }
    }
}
