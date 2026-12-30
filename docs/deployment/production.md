# Single-host production configuration

`compose.production.yaml` runs all eleven business services, Gateway, frontend, MySQL, Redis, MongoDB, Kafka and Caddy. Only Caddy publishes ports. This is a single-host configuration with one Kafka broker, not a highly available deployment or a demonstrated capacity target. Plan at least 16 GB RAM and measure workload before choosing production resources.

## Configure and validate

```bash
python3 scripts/production-secrets.py
# Edit .env.production locally: domain, certificate contact, providers and company legal information.
docker compose --env-file .env.production -f compose.production.yaml config --quiet
docker compose --env-file .env.production -f compose.production.yaml build
docker compose --env-file .env.production -f compose.production.yaml up -d --wait --wait-timeout 300
```

The generator creates missing local secrets with mode 0600, preserves existing keys and never prints their values. Keep the file in a secret store; do not commit or paste it into a chat. A changed document signing key invalidates outstanding download tickets. Existing refresh sessions require reauthentication after V008; this is intentional because complete pre-upgrade rotation history does not exist.

Point the chosen domain's DNS at the server and allow inbound TCP 80/443; UDP 443 is optional HTTP/3. Caddy obtains a real certificate only after the domain and network are configured. The development verification used Caddy's internal CA and a controlled upstream, verified the certificate chain and checked private-path rejection. It did not request or prove a public ACME certificate.

Configure actual issuer legal name, tax code, registration, representative and support details before using generated legal documents. Development/example identity data is not verified corporate information. Configure PayOS merchant credentials and HTTPS return/cancel URLs; register its webhook URL. If VNPay is enabled, use the matching merchant, secret, payment URL and native IPN URL for the same provider environment. A filled configuration is not a successful provider connection test.

Brevo requires an API key and a verified sender (`CCADRO_EMAIL_MODE`, `CCADRO_EMAIL_SENDER`, `CCADRO_EMAIL_SENDER_NAME`). No real email delivery or payment has been performed by the local tests. `PayOS`, email and Cloudinary account credentials were not supplied. Keep provider acceptance, delivery status and business settlement separate in monitoring.

For optional Cloudinary archival, set `DOCUMENT_ARCHIVE_PROVIDER=cloudinary` and all three Cloudinary account fields. Missing credentials fail startup in that mode. Uploads are authenticated assets; application downloads still authorize the current user and serve the authoritative private document. Default database mode works without Cloudinary. Historical documents require a separately reviewed archival backfill. Alert on `private_document_archive.status='FAILED'` or an increasing pending backlog; failed archival does not falsely mark an upload complete.

The example OSRM endpoint is suitable for functional exploration. Supply a managed/self-hosted road provider for real operations and configure the truck/traffic-capable provider before offering minimum-fuel routing. OSRM does not establish live traffic, truck-restriction compliance or an optimum-fuel guarantee.

## Migration preflight and recovery

Back up and test restore of MySQL, MongoDB, Kafka state and the Caddy certificate volume. Stop old writers during schema/application cutover. Preserve the previous application artifacts. Never solve a failed evidence migration by deleting rows or disabling evidence triggers.

Before V011/V012, review these read-only checks:

```sql
SELECT shipment_id,COUNT(*) FROM trip GROUP BY shipment_id HAVING COUNT(*)>1;
SELECT trip_id,COUNT(*) FROM proof_of_delivery GROUP BY trip_id HAVING COUNT(*)>1;
SELECT gateway_reference,COUNT(*) FROM payment_transactions
WHERE confirmation_source='VERIFIED_PAYOS_WEBHOOK' AND gateway_reference IS NOT NULL
GROUP BY gateway_reference HAVING COUNT(*)>1;
```

Reconcile ambiguous historical records first. The current model supports one trip per shipment and one final POD per trip. A genuine multi-leg shipment needs an explicit leg model, rather than discarding history to satisfy the index.

Flyway runs with the separate migration account because schema functions/triggers require deployment privileges. On fresh volumes, the init script reduces the application account to DML and function execution privileges. Existing volumes do not rerun init scripts; apply and verify the equivalent grants during the maintenance window. Do not give application processes root/SUPER privileges.

Once new writes or provider events have been accepted, reverting binaries alone is not a data rollback. Freeze writers, reconcile provider settlement and asynchronous work, then restore/replay verified changes under the recovery plan.

## Runtime boundaries

Liveness checks the process state; readiness checks its synchronous store. Asynchronous provider/Kafka delivery problems remain backlog/retry observations and must not be hidden behind a green process probe. `/livez` and `/readyz` are reachable inside the container network; Caddy rejects them externally. Gateway also rejects internal, actuator and API documentation surfaces.

Financial outbox work is durable before publication. Record acknowledgement with synchronous commits is retained; asynchronous commits are not selected for these consumers. Monitor producer errors, inbox retries, dead letters, expired leases, oldest pending event, contract review age and verified settlement counts alongside request latency and trace IDs. Single-broker Kafka cannot survive loss of the host or volume without recovery.

Set `CCADRO_OTLP_TRACES_ENDPOINT` to an OTLP HTTP receiver reachable from the application containers, including `/v1/traces`. Compose requires this value because the development loopback collector address cannot receive container exports. The configuration in `infra/observability` is the separate development monitoring stack; it is not automatically attached to this production network. Provision a private collector/backend, configure its retention/access and verify trace arrival plus metric scraping after deployment. A green process/readiness probe does not prove that traces were exported.

The dispatch adapter deliberately joins the shared MySQL transaction. POD confirmation currently crosses Tracking and Carbon with a retryable intermediate state. See [the remediation boundaries](../security/REMEDIATION.md). Splitting service databases requires redesigned outbox/acknowledgement workflows; changing connection URLs alone is insufficient.

## CI evidence

CI runs for main/master, feature and codex branches. MySQL migrations run before backend verification. The required Warehouse, MySQL, refresh, dispatch, VNPay, Redis and Mongo chat integration suites must execute; an entirely skipped required suite fails the reporting step. JUnit artifacts retain failures and skipped-case totals. Frontend CI uses the lockfile and checks lint, tests and the production build. Test completion time includes fixture/application startup and is not a request-latency measurement.

On Linux with Docker, `python3 scripts/check-caddy-boundary.py --report test-results/caddy.json` repeats the six local TLS checks from the same Caddy template. CI runs this separately. It uses a temporary internal CA and mock upstream; it does not replace checking the actual DNS, certificate and upstream services after deployment.
