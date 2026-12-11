# Gateway hardening — review branch, not production approval

Continue from `fix/gateway-production-hardening`, based on integration `b3470b3`, not legacy `main`. Carbon PR #1 is separate. This branch introduces no schema migration or automatic mutation retries.

## Architecture and policies

```mermaid
flowchart LR
  Client --> Edge[TLS edge + ModSecurity / OWASP CRS]
  Edge --> GA[Gateway A]
  Edge --> GB[Gateway B]
  GA & GB --> Routes[Explicit allowlisted service IDs]
  GA & GB --> Redis[Private shared quota + revocation store]
  GA & GB --> EA[Eureka A]
  GA & GB --> EB[Eureka B]
  EA <--> EB
  Routes --> Services[Healthy private service replicas]
```

Resolved platform: Spring Boot 4.0.10, Cloud 2025.1.5, Gateway 5.0.5 and Framework 7.0.11 on Java 17. All backend modules are upgraded together. The official Jackson 2 compatibility module preserves existing DTO/geometry/payment contracts; see [platform migration](PLATFORM_UPGRADE.md). The measured 321-component inventory has no Critical/High and six Medium findings; CI independently checks the current vulnerability database.

Static mode is default. `*_SERVICE_URL=http(s)://...` wins consistently for both routes and Identity introspection, including with registry fetching enabled. `discovery` selects explicit `lb://` service IDs; it never exposes arbitrary registry names. Actual IDs are identity-service, asset-service, shipment-service, routing-service, tracking-service, carbon-service, incident-service, notification-service, payment-service, hub-shipper-service, chat-service. Services must advertise reachable serving DNS/ports and `/livez` health. Extra LB caching is disabled; active health polling/refetch is 5s. Eureka still has its own cache/lease behavior, so no instant-failover claim is made.

Ordinary routes: connect 2s, response 30s by default, per-service circuit breakers with window 20/minimum 10/50% failure/open 15s. Identity has a separate breaker and total 5s client deadline; complete auth resolution is bounded at 6s including Redis. 401/403 introspection responses do not count as infrastructure failures. Authentication resolves before the downstream chain so a downstream exception cannot turn into 401. Redis revocation/limiter errors fail closed with 503. Linux native TCP keepalive/user timeout closes blackholed Redis connections so Sentinel primary discovery can run again; default `GATEWAY_SECURITY_REDIS_BLACKHOLE_TIMEOUT=5s` (validated 1–60 seconds). Disconnected command queues reject work and are bounded at 256 entries. Validate native transport support on the target platform.

Only exact GET `/tracking/stream`, `/notifications/stream`, `/hub-shipper/stream` under `/api/v1`, and Socket.IO routes are exempt from ordinary response timeout/breakers. Ordinary chat/tracking/hub/notification APIs remain bounded. Socket transport is a single fixed backend: **no socket affinity, shared session or socket HA claim**. Camera and geolocation remain permitted to same origin; microphone is disabled.

Browser SSE now uses fetch + Authorization; bearer tokens are removed from URLs before network I/O. Fragmented UTF-8/CRLF events, event IDs, bounded events, reconnect and abort are supported. Production disables legacy query bearer; local mode retains a migration option. Stop existing clients before disabling the legacy option if deploying frontend/backend separately. Refresh/close streams on logout. Existing streams are authenticated on establishment, not continuously re-introspected; terminate/reconnect them when authorization changes or enforce service-side revocation.

Quotas are atomic Redis fixed windows (not a token bucket), with expiration and no raw usernames/JWTs in keys. Pre-auth peer quotas execute as WebFilters before introspection; a principal quota executes after verified claims. Defaults: login 5/min/peer, registration 5/min/peer, refresh 30/min/peer and webhook 120/min/peer (separate buckets); other edge traffic 300/min/peer; user 120/min for general APIs; authenticated telemetry, device peer and device ID each 600/min in separate buckets. Auth device identifiers still require upstream credential verification. Retrying 429 should honor Retry-After, which conservatively returns the full window. NAT fairness and distributed password spraying require measured tuning/account controls at Identity; hashing names is not anonymity. This equivalent atomic mechanism deliberately does not use RedisRateLimiter's fail-open fallback.

Body caps: ordinary 10 MiB; explicit chat attachment/upload paths 25 MiB; webhook 1 MiB. Gateway counts consumed bytes without aggregation. Edge buffers bounded request bodies, checks chunked bytes before forwarding, and imposes header/URI/time limits. The secondary gateway guard alone may detect excess only after some bytes have reached upstream, so direct gateway ingress is forbidden. Webhook bytes are not transformed. CRS is upstream, digest-pinned, blocking `On`; response body inspection is off to preserve streaming. Tune DetectionOnly only in an isolated fixture, then rerun blocking tests. WebSocket handshake is inspected, upgraded frames and downstream object authorization require service checks.

Only exact socket IPs in `GATEWAY_SECURITY_TRUSTED_PROXY_ADDRESSES` may attest X-Verified-Client-IP and X-Verified-Proto. Identity forces Secure refresh cookies in its production profile; cookie refresh/logout require an exact allowed Origin. The edge re-resolves Gateway addresses through Docker DNS every five seconds, with a shared upstream zone, so container replacement does not require an edge restart. Edge overwrites it, drops incoming forwarding/internal-token headers, and Gateway strips all X-Auth-* before introspection. ForwardedHeaderTransformer and gateway forwarded-header generation are disabled. Do not add arbitrary private CIDRs to the trusted list. Gateways/registry/Redis/services have no published bypass ports in the overlay; management remains a separate loopback listener on 9888. Private scraper sidecars can share the gateway network namespace; never open management publicly to make scraping easier.

## Reproduce locally

Java 17, Maven, Docker Compose v2, Python 3 and Node.js required. For the optional passive ZAP check, use the official 2.17.1 archive with SHA-256 `422ef5424c291a6ed7154894e83df3f4e6fbad511465c0ceaf0fc47b0eb24a58`, set ZAP_HOME to the extracted directory and run `python3 infra/gateway/passive-scan.py`; no active scan is performed. No real credentials are required for the isolated lab, whose Identity and 11 upstream service IDs are deliberately synthetic fixtures.

```sh
GATEWAY_REDIS_TEST_PORT=6379 CHAT_TEST_MONGODB_URI=mongodb://127.0.0.1:27018/ccadro_chat_ci \
  mvn -B -f backend/pom.xml verify
cd frontend
npm ci
npm test -- --maxWorkers=2 --minWorkers=2
npm run lint
npm run build
cd ..
scripts/gateway-lab.sh up
scripts/gateway-lab.sh test
python3 infra/gateway/waf-audit-check.py
python3 infra/gateway/dns-rotation.py
scripts/gateway-lab.sh down
```

The real Redis integration test requires an isolated Redis on the selected port; if the env variable is absent it is explicitly skipped. Never present that skip as pass. Lab: HTTPS 127.0.0.1:18443, HTTP redirect 127.0.0.1:18080. Export its generated localhost SAN public certificate from the edge container and trust it explicitly as acceptance.py does; do not disable certificate verification. Docker `vfs` storage can require much more disk than logical image sizes (allow >10 GB free). No shared app/container should be stopped to free ports.

`compose.production.yaml` is a gateway-only deployment template, not a tested production installation. It requires real TLS files readable by the nonroot edge, exact origins, private managed HA Redis URL, and an existing private services network. Attach real services to the registry network with reachable DNS; isolate the registry from untrusted workloads. Rotate the demo-generated TLS certificate; never use it in production. Multi-host failure domains, internal mTLS/service authentication, managed Redis failover and socket HA remain deployment work. Do not run production overlay before release gates are satisfied.

## Evidence and remaining release gates

See [status matrix](STATUS.md), aggregate [evidence](evidence/), [recovery runbook](DISASTER_RECOVERY.md) and `infra/gateway/metrics-alerts.yaml`. Raw logs are kept out of Git; WAF access logs contain request ID/method/status/duration only. Native ModSecurity A/H/Z records traverse a memory-only FIFO; the pinned image's unbuffered awk reader emits numeric rule IDs only. The first controlled denial must produce an audit event, and bearer/cookie/ticket canaries must be absent from container logs. Monitor the reader and keep raw audit data out of external collectors. Response/error metrics remain available. Do not enable raw audit parts or headers/bodies/URLs in an external log collector.

CI builds/tests integration PRs and supports manual runs, runs the isolated blocking WAF/HA suite, and fails a separate vulnerability/secret gate on critical/high findings. A completed local run does not imply remote Actions passed. Real IAM/business/chat and encrypted MySQL/Mongo recovery evidence is described in [REAL_STACK.md](REAL_STACK.md); it uses attributed OSRM replay, synthetic GPS/checklists and sandbox callbacks. It does not establish calibrated carbon accuracy or provider settlement. See evidence for workload scope; the small k6 sample is not a capacity or SLA benchmark.

Official references used: [Gateway](https://docs.spring.io/spring-cloud-gateway/reference/), [Cloud Commons LoadBalancer](https://docs.spring.io/spring-cloud-commons/reference/spring-cloud-commons/loadbalancer.html), [Eureka](https://docs.spring.io/spring-cloud-netflix/reference/spring-cloud-netflix.html), [official CRS container](https://github.com/coreruleset/modsecurity-crs-docker). Source image digests are in `infra/gateway/images.env`; pinning prevents silent changes but does not apply security updates automatically.
