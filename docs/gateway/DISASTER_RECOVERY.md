# Gateway dependency recovery

> Báo cáo lịch sử. Đối chiếu trạng thái MySQL hiện hành và kết quả domain mới tại [kiểm tra triển khai domain](../deployment/DOMAIN_READINESS_VI.md); không dùng số liệu cũ như nghiệm thu production hiện tại.

Gateway and Eureka are reconstructable processes. Peer replication is availability, not backup or cross-region DR. Do not promote this lab to production.

| Dependency | Durable authority / recovery | Proposed target, awaiting operator agreement |
|---|---|---|
| MySQL 8.4 | Encrypted full backup + binlog PITR; preserve IAM sessions, revoked JWTs, dispatch/outbox and financial records together | RPO 5 min; RTO 60 min |
| MongoDB | Encrypted consistent snapshot/oplog restore; reconcile chat attachment references and socket tickets | RPO 5 min; RTO 60 min |
| Redis | Quotas may restart; revocations must be reconstructed from Identity durable state before allowing traffic. Use managed HA or supported Sentinel/Cluster + TLS/ACL and private endpoints | Auth state RPO 0 via durable authority; RTO 15 min proposed |
| Secrets/certificates | Encrypted versioned secret store, separate recovery owner and break-glass audit | RTO 30 min proposed |
| Gateway/Eureka/config | Versioned images/config, replace nodes in separate failure domains, repopulate registry from clients | RTO 15 min proposed |

These are proposed operating objectives, not measured promises or agreed SLA. A regional production restore drill has not been performed. Owners: platform on-call restores infrastructure, database operator owns PITR, security owner authorizes key restoration/rotation, operations validates business consistency before reopening writes.

1. Freeze public writes at the edge; preserve traces and failure timestamps without credentials. Do not erase production stores, force-push or run lab fixtures against real data.
2. Establish incident recovery timestamp and backup integrity from an independent catalogue. Restore to isolated private endpoints; decrypt only through recovery service identities. Verify backup hash and restore success; a hash alone is not proof of a usable backup.
3. Restore MySQL and MongoDB to consistent approved timestamps. Verify IAM sessions/revocations and financial outbox/idempotency records before reopening payments. Reconcile queued work; never replay ePOD/payment writes blindly.
4. Provision Redis HA and rebuild revocation authority. During uncertainty the gateway denies with 503, not a successful bypass. A new empty Redis alone is not an approved recovery.
5. Start registry peers, real services, then gateways. Verify cold discovery readiness, leases/health, CORS, internal token boundary and TLS. Keep registry, Redis and service ports private.
6. Run a sandbox login, own-tenant/cross-tenant shipment checks, route/telemetry, carbon status, payment sandbox and chat/stream reconnect with approved accounts. No real payment transaction is authorized by this runbook.
7. Security and operations jointly reopen edge traffic. Check error rate, circuit state, quota failures and p95/p99. Record measured RTO/RPO and reconciliation losses; update the proposed targets only after review.

`python3 infra/gateway/restore-drill.py` was executed only against the isolated Compose Redis fixture. It copies a synthetic RDB into a new network-isolated container and verifies a synthetic revocation key. See `evidence/redis-restore.json`. It does not demonstrate MySQL/MongoDB recovery, Redis HA, encrypted production backups or cross-region DR.

The additional `database-restore.py` drill encrypts/decrypts and restores isolated MySQL/Mongo fixtures into fresh namespaces, comparing exact data fingerprints; see `evidence/database-restore.json` and `REAL_STACK.md`. It does not validate production PITR, offsite retention or a regional restore. `redis-ha.json` records a local authenticated Sentinel primary partition with replicated revocation retained; asynchronous replication is not a zero-loss guarantee.

Rollback: keep the previous tested image set and config. The Boot/Cloud platform migration spans all backend services, so roll back the complete compatible image set together. Reconcile pending PROCESSING/RECOVERY_REQUIRED dispatches before reopening dispatch traffic. Drain the changed gateway from edge, restore previous image/config, then re-enable after readiness and regression tests. No schema change is introduced by this branch. Re-enable legacy query JWT only as a timed compatibility exception with secret-safe edge logs; prefer rolling frontend transport migration. Roll back WAF exclusions individually; production must not silently become DetectionOnly.
