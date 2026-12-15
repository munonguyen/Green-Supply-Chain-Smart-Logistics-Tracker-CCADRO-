# Release status and acceptance

> Báo cáo lịch sử. Đối chiếu trạng thái MySQL hiện hành và kết quả domain mới tại [kiểm tra triển khai domain](../deployment/DOMAIN_READINESS_VI.md); không dùng số liệu cũ như nghiệm thu production hiện tại.

**Draft; deployment acceptance remains incomplete.** The coordinated Boot 4/Cloud upgrade passes the local Critical/High dependency gate. Real IAM/business/chat regression and encrypted database restore now have passing evidence. Production network, operated HA, agreed recovery objectives and remote CI for the final revision still need verification. Carbon PR #1 remains separate and unmerged.

| Task | Implemented / measured | Remaining deployment acceptance |
|---|---|---|
| G01 | Integration baseline b3470b3 fetched again; current hardening branch is based on it | Review final PR diff and checks |
| G02 | Boot 4.0.10 / Cloud 2025.1.5 coordinated across all backend modules; explicit static/discovery routes and healthy-instance filtering | Real service registration/DNS and deployment connectivity |
| G03 | Separate SSE and Socket.IO routes; finite ordinary deadlines; real polling, websocket and fresh-ticket reconnect pass | Keep HTTP/polling/websocket on one fixed chat companion; multiple chat processes unsupported |
| G04 | Infrastructure 503 vs invalid 401/denied 403; revocation fail-closed; production query bearer disabled; real IAM logout revokes open socket | Already-open non-chat streams and operator session policy |
| G05 | Identity/forwarding spoof stripping; trusted proxy attests client IP and HTTPS; cross-tenant read/spoof test passes through real IAM | Deployment firewall/mTLS and exhaustive downstream object-authorization audit |
| G06 | Atomic shared Redis quota; separate anonymous/user/device keys; two-client concurrency and prior two-Gateway outage fixture | Managed Redis acceptance, account spraying/NAT traffic tuning |
| G07 | Fixed/chunked edge caps, streaming Gateway byte guard and controlled multipart; real signed sandbox webhook preserves verification | Real device credential/upload catalogue validation |
| G08 | Exact origins; independent Gateway websocket origin policy; secure Identity production cookies; cookie refresh/logout require allowed Origin | Actual browser HTTPS cookie policy in target environment |
| G09 | Official pinned blocking CRS; SQL/XSS regression; memory-only audit FIFO emits numeric rule IDs; credential canaries absent from logs | Application-wide false-positive tuning and monitoring of audit reader; websocket frames remain application responsibility |
| G10 | Per-service/Identity breakers; bounded transport failures; no automatic mutation retry; upstream 503 is preserved | Production deadlines, traffic/error budgets |
| G11 | Private two-peer registry profile; prior single/all-peer warm/cold/recovery evidence | Multi-host failure domains and lease/partition envelope |
| G12 | Two private gateways and TLS edge; authenticated Sentinel primary partition passes (6.217s, revocation retained); Gateway IP rotation passes without edge restart (5.599s) | Target-environment HA acceptance |
| G13 | Private native route/breaker metrics; Gateway observation names separated from Identity client; query URLs omitted from upstream spans; sanitized WAF rule events | Operated monitoring stack and representative workload |
| G14 | AES-256-GCM MySQL/MongoDB backup/decrypt/restore to fresh namespaces; 98 tables/322 rows and 3 collections/2 documents match; 4.515 seconds local restore+verification | Offsite key custody/retention, PITR, operator RTO/RPO agreement and region recovery |
| G15 | Full backend: 331 collected, 318 passed, 13 opt-in MySQL/warehouse tests skipped; real Redis/Mongo enabled; 21 real business checks and 11 chat checks pass; 321 dependencies: 0 Critical/High, 6 Medium; source secret scan: 0 at scan time | Final remote CI, remaining deployment gates |
| G16 | Platform migration, real-stack, security, HA/DR, rollback docs and reproducible CI | Keep PR draft until required deployment assumptions are validated |

## Acceptance mapping

A01–A13 have unit/static and controlled fixture coverage in the existing evidence. Their target deployment assumptions remain explicit above. The upgraded fixture passes all 32 scenarios. Both-peer registry loss preserves warm serving; cold start returns 503, then recovers 35.172 seconds after peers start. Sentinel promotion and edge DNS rotation have separate passing evidence. These local observations do not validate multi-host failure domains.

A14 now includes real IAM + MongoDB + single-process Socket.IO polling/websocket, wrong-Origin rejection, ticket replay rejection, message fanout/idempotence, fresh-ticket reconnect and revocation of an open socket (`chat-e2e.json`). Long SSE and ordinary deadlines remain covered by the fixture.

A15 now passes real login → customer shipment → recorded OSRM HTTP adapter → selected route → qualified dispatch → pre-trip checklist → driver departure → synthetic GPS → carbon missing-factor block → sandbox pending payment → invalid signature rejection → signed/duplicate callback (`business-e2e.json`). The real-stack test found and fixed a MySQL lock cycle across Shipment/Tracking; pending dispatch reservations now commit before remote trip creation and final assignment/outbox commit together. Ambiguous failures require reconciliation and explicit same-code resume; see `REAL_STACK.md`.

A16 full-reactor evidence is in `backend-release.json`, dependency/secret evidence in `security-summary.json`, sanitized CRS evidence in `waf-audit.json`, encrypted database restore evidence in `database-restore.json`. Remote run 48693567013 passed frontend, verify/lab, full business/recovery and the fresh security gate, and exposed the Redis blackhole issue. The subsequent bounded-socket fix and address-rotation check pass locally. Review the final revision's live PR checks; do not substitute older run outcomes.

## Limits that affect interpretation

The OSRM response is an attributed replay for reproducibility, not a live truck-routing or traveled-distance proof. GPS/checklists are synthetic and no payment provider is contacted. The carbon check proves unknown factors produce `BLOCKED`; it does **not** establish accurate measured CO2, WTW/TTW completeness, empty legs, fuel evidence or ISO 14083 compliance. Do not mark the separate Carbon draft as verified.

Six Medium dependency advisories remain visible without suppression; see `PLATFORM_UPGRADE.md`. The final local inventory scan downloaded the 2026-12-11 database, includes classified native Netty jars, and records its exact resolved-inventory hash. CI resolves/scans the complete backend with a fresh database. No container OS scan or exploitability assessment is claimed.

The official native ZAP 2.17.1 scan in `zap-summary.json` is a limited passive check of two public fixture endpoints. Earlier Docker/ZAP and HA startup attempts hit this workspace's 32 GB `vfs` storage limit; those failures are environment failures, never successful checks. Full backend logs and credentials remain private and are not committed. Local restore/load/failover timings are not SLAs.
