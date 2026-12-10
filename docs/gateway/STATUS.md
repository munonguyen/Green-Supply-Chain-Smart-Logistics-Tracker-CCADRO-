# Release status and acceptance

**Draft; not releasable.** Blocking CVE findings require a coordinated supported Spring Boot/Cloud upgrade and regression testing. No merge or production deployment is authorized by a green fixture suite. Carbon PR #1 remains separate.

| Task | Implementation / evidence | Remaining gate |
|---|---|---|
| G01 | Remote branch verified 7 ahead/0 behind integration; clean worktree; baseline verify passed | None for inspected baseline |
| G02 | Consistent HTTP override and explicit discovery; service IDs verified; active healthy-instance filtering; static override test + two-instance fixture | Production DNS/registration/network validation |
| G03 | Exact SSE/socket routes; ordinary HTTP deadlines; SSE bearer transport and reconnect implementation | Real Socket.IO origin/ticket/polling-affinity/reconnect E2E; one socket backend remains |
| G04 | Infrastructure 503 vs invalid 401/denied 403; downstream exceptions preserved; revocation fails closed; query bearer disabled in production; log redaction tests | Real IAM/session revocation E2E and service-side handling of already-open streams |
| G05 | Spoofed identity/forwarding headers stripped; exact trusted peer boundary; private management and no published service bypass | Actual deployment firewall/mTLS and downstream object-authorization E2E |
| G06 | Atomic Redis quota; pre-auth peer/device + post-auth principal; two-client concurrency/window test and two-gateway quota/outage fixture | Account-key spraying/NAT fairness tuning and managed Redis failover |
| G07 | Fixed and chunked edge caps; streaming gateway byte guard; ordinary/multipart controlled tests | Actual service-specific webhook/device credentials and upload catalogue verification |
| G08 | Validated exact origins; narrow headers; deterministic security filter ordering; CORS/error tests; camera/GPS kept same-origin | Real deployment cookie policy and Socket.IO origin test |
| G09 | Official digest-pinned CRS + TLS edge; blocking mode; SQL/XSS denial and normal Vietnamese/JSON/multipart tests | Real app false-positive tuning; sanitized rule-ID audit sink; upgraded websocket frame coverage remains application responsibility |
| G10 | Separate per-service and Identity breakers; no mutation retry; measured open/half-open/recovery and isolation | Production budgets and traffic tuning |
| G11 | Standalone preserved; private peer profile + two-peer demo; one-peer/all-peer warm/cold/recovery drill | Multi-host/failure-domain deployment and actual lease/partition envelope |
| G12 | Two private gateways behind TLS edge; gateway/upstream/peer losses and Redis outage tested; production overlay supplied | Managed Redis HA/Sentinel/Cluster failover, network partition and full stack deployment |
| G13 | Native route/breaker metrics verified privately; W3C tracing verified edge→gateway→fixture; initial dashboard/alerts and safe WAF status logs | Operated monitoring stack, sanitized CRS rule audit, representative production workload |
| G14 | Inventory, proposed RTO/RPO, restore/rollback runbook; isolated Redis RDB restore drill | Operator agreement, encrypted backups and MySQL/MongoDB/region restore drills |
| G15 | Gateway/Eureka + real Redis test; frontend tests/lint/build; controlled HA; resolved-inventory CVE and source secret scan; CI gates | CVE gate fails; full business E2E and remote CI approval remain mandatory. ZAP status below |
| G16 | Policy/config/commands/HA/security/recovery docs, env example, lab scripts, CI and evidence | Review draft PR; no merge or production-ready claim |

## Acceptance matrix mapping

| Gate | Current evidence |
|---|---|
| A01 | Gateway build/start in static HTTP tests and discovery fixture |
| A02 | Two healthy instances receive requests; distribution in ha-acceptance.json |
| A03 | Actual 504 deadline, active upstream exclusion, all-upstream loss 503 |
| A04 | Single peer plus all-peer warm/cold/recovery drill in registry-failover.json |
| A05 | One gateway loss: new requests continue |
| A06 | Invalid/blacklisted 401, forbidden 403 and trusted header regression tests; live spoof fixture |
| A07 | Redis/Identity outage gives 503, no incorrect invalid-token 401 |
| A08 | Allowed and denied preflight, header count and validation tests |
| A09 | Shared Redis atomic concurrent quota, reset, two-gateway peer quota and spoof test |
| A10 | Actual fixed/chunked 413 and valid multipart |
| A11 | Controlled CRS XSS/SQL blocks and normal requests; limited fixture coverage |
| A12 | Private routes denied; no published bypass; production network enforcement not verified |
| A13 | Open/half-open, unrelated route isolation, no write replay |
| A14 | SSE beyond ordinary timeout passes; real Socket.IO E2E **not verified** |
| A15 | Frontend regression covers UI flows; real login→shipment→payment sandbox→chat E2E **not verified** |
| A16 | Local build/metrics/trace evidence; security gate **fails CVEs**; remote CI must be inspected separately |

All P0 release gates are not complete. Do not convert the PR from draft merely because the local isolated suite passes.

## Exact commands and limitations

Commands are in README.md, CI and infra/gateway scripts. `security-scan.py` intentionally exits nonzero for any critical/high advisory or source secret; currently there are critical/high inherited dependencies. The dependency inventory includes compile/runtime/provided, excludes tests and development scope, and is not an exploitability assessment or container OS scan.

ZAP container attempts failed during image layer registration on the 32 GB Docker vfs workspace with `no space left on device`. This is an environment failure, not a successful scan. The official 2.17.1 native archive was then verified by its GitHub asset SHA-256 and successfully used for a passive scan of two public fixture JSON endpoints; see zap-summary.json. This is limited passive coverage, not a full authenticated ZAP baseline or active business scan. Reproduce the container approach only with sufficient storage: pull the official zaproxy image, pin its resolved digest, and run a baseline against the isolated lab's localhost edge with its trusted test certificate. Never point controlled attack tests at a live external service.

Test logs initially caught a CORS mock URI setup issue, frontend CPU-contention timeout, missing SAN in generated demo TLS, and edge marking gateways unhealthy on downstream service 503. Those issues were corrected and the relevant checks rerun; do not quote early failed attempts as final passes. k6 uses strict certificate verification and now waits for serving readiness. Circuit open/half-open tests drive one named private Gateway replica because breaker state is deliberately per replica; edge round-robin codes cannot prove an individual state transition. Independent outage scenarios now wait for both serving gateways to recover between failures, rather than carrying an open Identity circuit into a registry-only test. Small fixture timings are not SLAs. Raw runtime logs and secret scan output are not committed.
