# Isolated business and recovery checks

Run only against local synthetic fixtures. `real-stack.py` binds all JVMs to loopback and creates a new `gateway_release_e2e_<random>` MySQL schema and MongoDB database. It never drops an existing database. Accounts, signer keys, callback secrets, JVM logs and run state remain under `/tmp/verdant-real-stack` (directory 0700, state 0600). Do not upload that directory or raw logs as CI artifacts.

## Prerequisites and execution

Use Java 17 and Maven. Provide local Redis on port 6379, a test-only MySQL container named `ccadro-audit-mysql` on 3306 and MongoDB named `verdant-release-mongo` on 27018. CI starts digest-pinned official MySQL 8.4 and MongoDB 7 images. `E2E_MYSQL_ROOT_PASSWORD` overrides the isolated fixture password; never point these scripts at a real database.

```bash
python3 -m venv /tmp/verdant-test-python
/tmp/verdant-test-python/bin/pip install pymysql==1.1.2 bcrypt==5.0.0 cryptography==46.0.3
GATEWAY_REDIS_TEST_PORT=6379 CHAT_TEST_MONGODB_URI=mongodb://127.0.0.1:27018/ccadro_chat_ci \
  mvn -B -f backend/pom.xml verify
npm ci --ignore-scripts --prefix frontend
/tmp/verdant-test-python/bin/python infra/gateway/real-stack.py start
/tmp/verdant-test-python/bin/python infra/gateway/business-e2e.py
node infra/gateway/chat-e2e.mjs
/tmp/verdant-test-python/bin/python infra/gateway/real-stack.py stop
/tmp/verdant-test-python/bin/python infra/gateway/database-restore.py \
  --state /tmp/verdant-real-stack/previous-<exact-run-database>.json
```

Use one fresh stack per business run: completed dispatches retain their vehicle and driver assignments. The real Java services use actual MySQL/MongoDB/Redis and Identity. OSRM's HTTP response is an attributed recorded fixture (`infra/gateway/fixtures/README.md`), GPS points are synthetic and callbacks use a local sandbox HMAC. No real payment provider is contacted. Kafka listeners/delivery are outside this test; this does not prove outbox-to-broker-to-consumer delivery.

Chat covers actual IAM validation, HTTP membership denial, polling, websocket, origin denial, single-use ticket replay denial, idempotent messages, fanout, fresh-ticket reconnect and revocation of an open socket. Production must keep chat HTTP, polling and websocket on one fixed companion process; tickets and live socket ownership do not support multiple chat processes.

## Dispatch transaction boundary

The real-stack test exposed a shared-schema deadlock: Shipment held parent/asset row locks across the HTTP call that inserted Tracking's foreign-key rows. Reservation and pending order now commit in a short transaction before remote calls. A final transaction commits the assigned dispatch, shipment status, saga success and outbox record together. Remote calls have finite connect/read deadlines.

An ambiguous remote failure leaves the order `PROCESSING`, saga `RECOVERY_REQUIRED` and assets reserved. Explicitly submit the **same dispatch code and assignment** after reconciliation; Tracking's shipment key is reused. A concurrent in-progress request cannot reserve or resume the order again. Do not free assets after a timeout: the remote trip may already exist. A process crash can leave a `STARTED` saga requiring operator reconciliation; there is no automatic stale-saga recovery claim. Confirm trip, route and asset ownership before an operator changes that state. Use the complete previous application image set for rollback, and reconcile pending sagas before reopening dispatch traffic.

## Encrypted database recovery

After stopping the owned JVMs, the restore script encrypts MySQL dump and MongoDB archive bytes with AES-256-GCM, verifies authenticated decryption, then restores into new `gateway_release_restore_<random>` namespaces. It compares every base-table row and MongoDB document by deterministic fingerprints. Source databases are retained. Key material and encrypted backups stay private for the local drill; production needs separately controlled key custody, offsite copies, retention, PITR and an agreed RTO/RPO. Local restoration time is not a recovery SLA.

## Redis primary partition

```bash
docker compose --env-file infra/gateway/images.env \
  -f infra/gateway/compose.yaml -f infra/gateway/redis-ha.yaml up --build -d
python3 infra/gateway/redis-failover.py
docker compose --env-file infra/gateway/images.env \
  -f infra/gateway/compose.yaml -f infra/gateway/redis-ha.yaml down
```

The private overlay adds one primary, two replicas and three password-authenticated Sentinels (quorum 2). Fixed private cache addresses prevent DNS lookup stalls during the deliberate primary partition. Gateway uses finite native TCP user timeout/keepalive so a blackholed old-primary socket closes and reconnects through Sentinel. The Linux fixture reached repeated authorized=200/revoked=401 outcomes in 6.217 seconds. Both replicas acknowledged the revocation before the partition; any revoked=200 fails immediately, while temporary 503 is allowed only within the recovery deadline. The test acknowledges a synthetic revoked JTI on a replica, partitions the primary, verifies a different primary and checks continued rejection of the JTI through Gateway. Credentials are test-only. Production needs provisioned TLS/ACL secrets, failure-domain separation and durable IAM authority. Redis asynchronous replication does not provide a zero-loss guarantee.

`python3 infra/gateway/dns-rotation.py` changes one Gateway address and stops the other Gateway, requiring the unchanged edge process to serve through the new address. The local run recovered in 5.599 seconds without restarting/reloading edge. These are local observations, not an availability SLA.

Docker's `vfs` storage driver may require well over 10 GB free for the complete fixture. Build first, remove only owned obsolete build cache/images, then start containers; run database and Gateway fixtures sequentially on constrained machines. Do not treat an out-of-space startup failure as an HA pass.
