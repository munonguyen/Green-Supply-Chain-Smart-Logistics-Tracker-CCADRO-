package com.ccadro.gateway.configuration;

import com.ccadro.gateway.dto.ApiResponse;
import com.ccadro.gateway.dto.response.IntrospectResponse;
import com.ccadro.gateway.service.IdentityService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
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
    ServerHttpRequest sanitizedRequest =
        exchange
            .getRequest()
            .mutate()
            .headers(
                headers -> {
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
            : identityService.introspect(rawToken)
                .map(result -> new AuthenticationDecision(result.getResult(), null))
                .switchIfEmpty(Mono.error(new IllegalStateException("Empty identity response"))))
        .timeout(authenticationDeadline)
        .onErrorResume(org.springframework.web.reactive.function.client.WebClientResponseException.Unauthorized.class,
            error -> Mono.just(new AuthenticationDecision(null, HttpStatus.UNAUTHORIZED)))
        .onErrorResume(error -> Mono.just(new AuthenticationDecision(null, HttpStatus.SERVICE_UNAVAILABLE)))
        .flatMap(decision -> {
          if (decision.error() == HttpStatus.SERVICE_UNAVAILABLE) return unavailable(exchange.getResponse());
          IntrospectResponse claims = decision.claims();
          if (decision.error() != null || claims == null || !claims.isValid()) return unauthenticated(exchange.getResponse());
          if (!isAuthorized(path, sanitizedRequest.getMethod(), claims.getScope(), claims.getCustomerId()))
            return forbidden(exchange.getResponse());
          ServerHttpRequest authenticatedRequest =
              sanitizedRequest
                  .mutate()
                  .header(
                      "X-Auth-Email",
                      claims.getEmail() != null ? claims.getEmail() : "")
                  .header(
                      "X-Auth-Username",
                      claims.getUsername() != null ? claims.getUsername() : "")
                  .header(
                      "X-Auth-Scope",
                      claims.getScope() != null ? claims.getScope() : "")
                  .header(
                      "X-Auth-Hub-Code",
                      claims.getAssignedHubCode() != null
                          ? claims.getAssignedHubCode()
                          : "")
                  .header(
                      "X-Auth-Shipper-Code",
                      claims.getAssignedShipperCode() != null
                          ? claims.getAssignedShipperCode()
                          : "")
                  .header(
                      "X-Auth-Customer-Id",
                      claims.getCustomerId() != null ? claims.getCustomerId() : "")
                  .header(
                      "X-Auth-Session-Id",
                      claims.getSessionId() != null ? claims.getSessionId() : "")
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

    Mono<Boolean> jtiCheck =
        (peek.jti != null && !peek.jti.isBlank())
            ? reactiveRedisTemplate.hasKey(JTI_BLACKLIST_PREFIX + peek.jti)
            : Mono.just(false);

    Mono<Boolean> sidCheck =
        (peek.sid != null && !peek.sid.isBlank())
            ? reactiveRedisTemplate.hasKey(SESSION_REVOKED_PREFIX + peek.sid)
            : Mono.just(false);

    Mono<Boolean> userRevokedCheck =
        (peek.sub != null && !peek.sub.isBlank() && peek.iatSec > 0)
            ? reactiveRedisTemplate
                .opsForValue()
                .get(USER_REVOKED_BEFORE_PREFIX + peek.sub.toLowerCase(Locale.ROOT).trim())
                .map(
                    val -> {
                      try {
                        return peek.iatSec < Long.parseLong(val.trim());
                      } catch (NumberFormatException invalidState) {
                        throw new IllegalStateException("Invalid revocation state");
                      }
                    })
                .defaultIfEmpty(false)

            : Mono.just(false);

    return Mono.zip(jtiCheck, sidCheck, userRevokedCheck)
        .map(
            tuple ->
                Boolean.TRUE.equals(tuple.getT1())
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
    Set<String> roles = new java.util.HashSet<>();
    if (scope != null) {
      Arrays.stream(scope.split("\\s+"))
          .filter(token -> token.startsWith("ROLE_"))
          .map(token -> token.substring(5))
          .forEach(roles::add);
    }
    if (roles.contains("ADMIN")) return true;
    String verb = method != null ? method.name() : "GET";

    if (path.startsWith(apiPrefix + "/admin/system/")) return roles.contains("ADMIN");

    boolean isOps = roles.contains("OPERATOR") || roles.contains("DISPATCHER");
    boolean isSafety = roles.contains("OPERATOR") || roles.contains("SAFETY_MANAGER");
    boolean isAuditor = roles.contains("OPERATOR") || roles.contains("ESG_AUDITOR");
    boolean isHubMgr = roles.contains("HUB_MANAGER");
    if (path.equals(apiPrefix + "/operations/dashboard")) return verb.equals("GET") && isOps;

    if (!verb.equals("GET")
        && !path.equals(apiPrefix + "/users/me")
        && (path.startsWith(apiPrefix + "/users")
            || path.startsWith(apiPrefix + "/permissions")
            || path.startsWith(apiPrefix + "/roles"))) return false;
    if (path.equals(apiPrefix + "/companies/onboarding/me")) {
      return roles.contains("CUSTOMER") && (verb.equals("GET") || verb.equals("POST"));
    }
    if (roles.contains("REVIEWER") && verb.equals("GET")
        && path.equals(apiPrefix + "/branches")) return true;
    if (path.startsWith(apiPrefix + "/users")
        || path.startsWith(apiPrefix + "/roles")
        || path.startsWith(apiPrefix + "/permissions")
        || path.startsWith(apiPrefix + "/companies")
        || path.startsWith(apiPrefix + "/branches")
        || path.startsWith(apiPrefix + "/staff")) {
      return path.equals(apiPrefix + "/users/me") || isOps || isSafety || isAuditor;
    }
    if (path.startsWith(apiPrefix + "/auth/hub-audit-logs")) {
      return verb.equals("GET") && (isHubMgr || roles.contains("HUB_AUDITOR"));
    }
    if (path.startsWith(apiPrefix + "/auth/hub-accounts")) {
      return isHubMgr || (verb.equals("GET") && roles.contains("HUB_AUDITOR"));
    }
    if (path.startsWith(apiPrefix + "/shipments")) {
      if (path.contains("/customer/")) {
        String[] customerPath =
            path.substring(path.indexOf("/customer/") + "/customer/".length()).split("/", -1);
        if (customerPath.length != 1
            && !(customerPath.length == 2 && Set.of("page", "summary").contains(customerPath[1])))
          return false;
        String requestedCustomer = customerPath[0];
        return roles.contains("CUSTOMER")
            && customerId != null
            && !customerId.isBlank()
            && requestedCustomer.equalsIgnoreCase(customerId);
      }
      if (verb.equals("POST") && path.equals(apiPrefix + "/shipments"))
        return roles.contains("CUSTOMER") || isOps;
      return verb.equals("GET") ? isOps || isAuditor || roles.contains("DRIVER") : isOps;
    }
    if (path.startsWith(apiPrefix + "/routing") || path.startsWith(apiPrefix + "/routes")) {
      if (verb.equals("GET")) {
        return isOps || isAuditor || roles.contains("DRIVER");
      }
      return isOps;
    }
    if (path.startsWith(apiPrefix + "/tracking")) {
      if (path.endsWith("/stream") && roles.contains("DRIVER") && !isOps) return false;
      if (path.contains("/reroute-proposals/") && path.endsWith("/decision")) return isOps;
      if (path.contains("/telemetry")) {
        return verb.equals("GET")
            ? isOps || isSafety || isAuditor || roles.contains("DRIVER")
            : roles.contains("DRIVER");
      }
      if (path.endsWith("/start")) return roles.contains("DRIVER");
      if (path.endsWith("/complete")) return isOps || roles.contains("DRIVER");
      if (!verb.equals("GET")) return isOps;
      return isOps || isSafety || isAuditor || roles.contains("DRIVER");
    }
    if (Set.of(
                apiPrefix + "/assets/customer/containers",
                apiPrefix + "/assets/customer/drivers/page")
            .contains(path)
        && verb.equals("GET"))
      return roles.contains("CUSTOMER") && customerId != null && !customerId.isBlank();
    if (path.startsWith(apiPrefix + "/assets/quality-reviews"))
      return roles.contains("REVIEWER") && (
          verb.equals("GET") && path.equals(apiPrefix + "/assets/quality-reviews/page")
          || verb.equals("PATCH") && path.matches(apiPrefix + "/assets/quality-reviews/[^/]+/handling"));
    if (path.startsWith(apiPrefix + "/assets")) return authorizeAssets(path, verb, roles);
    if (path.startsWith(apiPrefix + "/incidents")) {
      if (path.endsWith("/resolve") || path.contains("/demerits/") && path.endsWith("/review"))
        return isSafety;
      if (verb.equals("POST")) return roles.contains("DRIVER") || isOps || isSafety;
      if (verb.equals("GET")) return isOps || isSafety || roles.contains("DRIVER");
      return isOps || isSafety;
    }
    if (path.startsWith(apiPrefix + "/carbon/energy")) {
      if (verb.equals("GET")) return isOps || isAuditor || isSafety;
      if (path.endsWith("/estimate")) return isOps || isAuditor || isSafety;
      if (path.endsWith("/observations")) return isOps || roles.contains("DRIVER");
      return roles.contains("ADMIN") || isAuditor;
    }
    if (path.startsWith(apiPrefix + "/carbon")) {
      if (verb.equals("GET"))
        return isOps || isAuditor || roles.contains("CUSTOMER") || roles.contains("DRIVER");
      return isOps || isAuditor || roles.contains("DRIVER");
    }
    if (path.startsWith(apiPrefix + "/notifications")) {
      if (path.endsWith("/broadcast")) return isOps || isSafety;
      if (path.endsWith("/acknowledge")) return isOps || isSafety;
      if (path.equals(apiPrefix + "/notifications/email")) return false;
      return isOps || isSafety || roles.contains("DRIVER");
    }
    if (path.startsWith(apiPrefix + "/payments") || path.startsWith(apiPrefix + "/contracts")) {
      return roles.contains("CUSTOMER") || isOps;
    }
    if (path.startsWith(apiPrefix + "/hub-shipper")) {
      return isOps || roles.contains("DRIVER") || isHubMgr
          || roles.contains("HUB_SHIPPER")
          || roles.contains("SHIPPER")
          || (verb.equals("GET") && roles.contains("HUB_AUDITOR"));
    }
    if (path.startsWith(apiPrefix + "/chat")) {
      return roles.contains("CUSTOMER")
          || roles.contains("DRIVER")
          || isOps
          || isHubMgr
          || roles.contains("HUB_SHIPPER")
          || roles.contains("SHIPPER");
    }
    if (path.equals(apiPrefix + "/health")) return verb.equals("GET") && !roles.isEmpty();
    if (path.startsWith(apiPrefix + "/auth/")) {
      String action = path.substring((apiPrefix + "/auth/").length());
      return !roles.isEmpty()
          && (Set.of("introspect", "chat-directory", "logout-all", "sessions", "change-password")
                  .contains(action)
              || (verb.equals("DELETE") && action.matches("sessions/[^/]+")));
    }
    if (path.equals(apiPrefix + "/applications") || path.startsWith(apiPrefix + "/applications/"))
      return roles.contains("REVIEWER") && (
          verb.equals("GET") && (path.equals(apiPrefix + "/applications") || path.equals(apiPrefix + "/applications/page"))
          || verb.equals("PATCH") && path.matches(apiPrefix + "/applications/[^/]+/stage")
          || verb.equals("POST") && path.matches(apiPrefix + "/applications/[^/]+/(approve|reject)"));
    if (path.equals(apiPrefix + "/hub-iam") || path.startsWith(apiPrefix + "/hub-iam/")) {
      return isHubMgr || (verb.equals("GET") && roles.contains("HUB_AUDITOR"));
    }
    return false;
  }

  private boolean authorizeAssets(String path, String verb, Set<String> roles) {
    boolean isOps = roles.contains("OPERATOR") || roles.contains("DISPATCHER");
    boolean isSafety = roles.contains("OPERATOR") || roles.contains("SAFETY_MANAGER");
    boolean isAuditor = roles.contains("OPERATOR") || roles.contains("ESG_AUDITOR");
    boolean isHubMgr = roles.contains("HUB_MANAGER");

    if (path.matches(apiPrefix + "/assets/warehouses(?:/.*)?")
        || path.matches(apiPrefix + "/assets/warehouse-releases(?:/.*)?")) {
      if (verb.equals("GET")) return isOps || roles.contains("CUSTOMER");
      if (path.equals(apiPrefix + "/assets/warehouses"))
        return false; // ADMIN is handled before this method.
      if (path.endsWith("/external-releases"))
        return verb.equals("POST") && (isOps || roles.contains("CUSTOMER"));
      return verb.equals("POST") && isOps;
    }
    if (path.matches(apiPrefix + "/assets/containers/[^/]+/manifest-receipt"))
      return verb.equals("POST") && (isOps || isHubMgr);

    if (path.equals(apiPrefix + "/assets/vehicle-fuels")
        || path.equals(apiPrefix + "/assets/vehicle-fuels/batch-optimize")
        || path.matches(apiPrefix + "/assets/vehicles/[^/]+/fuel-(profile|assessment)")) {
      boolean reader = isOps || isSafety || isAuditor;
      return (verb.equals("GET")
              || (verb.equals("POST")
                  && (path.endsWith("/fuel-assessment") || path.endsWith("/batch-optimize"))))
          ? reader
          : verb.equals("PUT") && (isOps || isSafety);
    }
    if (path.equals(apiPrefix + "/assets/fuel-stations")
        || path.matches(apiPrefix + "/assets/fuel-stations/[^/]+/(authorize|transactions)")
        || path.equals(apiPrefix + "/assets/fuel-transactions")
        || path.equals(apiPrefix + "/assets/container-fuel-units")) {
      if (verb.equals("GET")) {
        return isOps || isSafety || isAuditor;
      }
      return verb.equals("POST") && (isOps || isSafety);
    }

    if (path.matches(
        apiPrefix + "/assets/(containers|drivers|staff-drivers)/[^/]+/transport-history")) {
      return verb.equals("GET") && (isOps || isSafety);
    }
    // Container management needs the destination catalogue and manifest, not hub dispatch powers.
    if (verb.equals("GET")
        && (path.equals(apiPrefix + "/assets/shipper-hubs")
            || path.equals(apiPrefix + "/assets/shipper-hubs/manifest-items"))
        && (isOps || isSafety)) {
      return true;
    }
    if (path.contains("/shipper-hubs") || path.contains("/shipper-handovers")) {
      if (verb.equals("GET"))
        return roles.contains("SHIPPER")
            || isHubMgr
            || roles.contains("DRIVER")
            || roles.contains("HUB_SHIPPER")
            || roles.contains("HUB_AUDITOR");
      return roles.contains("SHIPPER")
          || isHubMgr
          || roles.contains("DRIVER")
          || roles.contains("HUB_SHIPPER");
    }
    if (path.matches(apiPrefix + "/assets/containers/[^/]+/device-connection")) {
      return isOps || isSafety;
    }
    if (path.startsWith(apiPrefix + "/assets/drivers/dispatch-eligibility")) {
      return verb.equals("GET") && (isOps || isSafety);
    }
    if (path.equals(apiPrefix + "/assets/drivers/page"))
      return verb.equals("GET") && (isOps || isSafety || isAuditor);
    if (path.equals(apiPrefix + "/assets/drivers") && verb.equals("POST")) return false;
    if (path.contains("/inspections"))
      return verb.equals("GET") ? isSafety || roles.contains("DRIVER") : roles.contains("DRIVER");
    if (path.contains("/maintenances")) return isSafety;
    if (path.contains("/messages"))
      return roles.contains("CUSTOMER") || roles.contains("DRIVER") || isOps;
    if (path.contains("/reviews")) return roles.contains("CUSTOMER") || isOps;
    if (path.contains("/containers") || path.contains("/drivers")) {
      if (!verb.equals("GET"))
        return isOps
            || isSafety
            || (roles.contains("DRIVER")
                && path.contains("/containers")
                && (path.contains("/epod") || path.contains("/telemetry")))
            || (roles.contains("DRIVER") && path.contains("/drivers") && path.endsWith("/status"));
      return isOps
          || isSafety
          || roles.contains("DRIVER")
          || roles.contains("CUSTOMER")
          || isAuditor;
    }
    if (verb.equals("GET")) {
      return isOps || isSafety || roles.contains("DRIVER");
    }
    return isOps || isSafety;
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
        && (HttpMethod.GET.equals(request.getMethod())
            || HttpMethod.POST.equals(request.getMethod()))
        && request.getQueryParams().getFirst("ticket") != null) {
      return true;
    }
    HttpMethod method = request.getMethod();
    if (path.equals(apiPrefix + "/careers/openings")
        || path.equals(apiPrefix + "/careers/status")) {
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
    ApiResponse<?> apiResponse = ApiResponse.builder().code(1403).message("Forbidden").build();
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
