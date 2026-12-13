# MySQL 8.4 LTS

The relational services now use MySQL 8.4, Connector/J and Hibernate MySQL Spatial. Chat also uses MySQL from V009; see [SQL cutover](simplification/MYSQL_ONLY_VI.md). Redis and Kafka retain their existing responsibilities. Original PostgreSQL migrations remain immutable historical files in `backend/db/migration`; Flyway uses **`backend/db/mysql`**.

## New installation

Requirements: Java 17, Maven, Docker Compose v2 with `--wait`, Node 20+, Python 3.

1. Run `./scripts/setup.sh`. It creates local credentials in the ignored `.env`, starts MySQL/Redis/Kafka and runs MySQL migrations. Secrets are generated once; there is no default production administrator password.
2. Install database utilities: `python3 -m pip install -r scripts/database/requirements.txt`.
3. Export the local configuration (`set -a; source .env; set +a`) and run `python3 scripts/database/bootstrap-admin.py --email YOUR_EMAIL`. The password prompt does not echo. This command refuses to modify an installation that already has users.
4. Run `make start`. Optional synthetic fixtures: `make seed`. Test account resets remain explicitly opt-in and separate from startup.

`MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD` configure the local database. Runtime services receive equivalent `DB_*` values through `dev-start.sh`. All JDBC URLs use UTC, printable UUIDs, microsecond DATETIME and affected-row semantics. Flyway uses a schema migration account (`MYSQL_MIGRATION_USER/PASSWORD`, locally generated root credentials by default); application services do not need server-wide privileges. Use a separate restricted DML account in production.

MySQL tools such as Workbench or DBeaver can connect to the configured host/port/database with the application credentials from your local `.env`. Do not paste passwords into chat or commit that file.

## Existing PostgreSQL installation

Keep a verified PostgreSQL backup and the old application artifacts. This is a controlled copy/cutover, **not CDC**. Never point new MySQL binaries at PostgreSQL.

1. Provision an empty MySQL database with `utf8mb4_0900_bin`, UTC and InnoDB. Run **only V001** first:
   ```bash
   # Supply the migration account password through MYSQL_PASSWORD, not command-line arguments.
   mvn -N -f backend/pom.xml flyway:migrate -Dflyway.target=1 \
     -DMYSQL_DATABASE=YOUR_TARGET -DMYSQL_USER=YOUR_MIGRATION_USER
   ```
2. Stop source writers, schedulers and consumers for the final copy. Keep webhooks queued for retry. Export `PG_DSN` and target `MYSQL_HOST/PORT/DATABASE/USER/PASSWORD` privately. Run:
   ```bash
   python3 scripts/database/migrate-postgres-to-mysql.py --report /private/path/migration-report.json
   ```
   It opens a read-only repeatable-read PostgreSQL snapshot, refuses nonempty targets, verifies source geometry SRIDs/validity, copies parameterized batches, checks every table's count/checksum and checks every foreign key before commit. No row values or credentials are printed. A mismatched row, precision or relationship aborts the copy. The target must not yet have V002's immutability triggers: those would also fire while restoring historical departures.
3. Run remaining MySQL migrations. They install immutable-evidence triggers, monotonic email versions, operational views and reference permissions. No user passwords are seeded by migrations.
4. Verify again before switching traffic:
   ```bash
   python3 scripts/database/migrate-postgres-to-mysql.py --verify-only --report /private/path/final-verification.json
   ```
   Start the MySQL application artifacts with the new private credentials. Check readiness, login, filtered/paged queries, geographic coordinates, contracts, payment reconciliation and inbox/outbox. Kafka consumer offsets are retained; do not reset them. Stable event IDs and imported inbox records handle redelivery.

For a schema loaded directly from these SQL files rather than Flyway, baseline only after independently confirming the exact installed migration version. Do not enable automatic baselining of arbitrary existing databases.

## Compatibility decisions

| PostgreSQL feature | MySQL behavior |
|---|---|
| UUID | `CHAR(36)`, explicit Hibernate and native JDBC conversion; relationships preserve IDs |
| timestamptz | UTC `DATETIME(6)`, including dates beyond 2038; no server-local conversion |
| monetary numeric/BIGINT | exact DECIMAL/BIGINT; no floating point conversion |
| bytea / text evidence | LONGBLOB / LONGTEXT; original bytes and stored hashes preserved |
| JSONB | JSON; comparison parses numbers without float/Decimal-context rounding |
| hub_iam schema | same database, unchanged table names; collision preflight |
| partial unique telemetry event index | nullable generated marker plus UNIQUE, preserving deduplication |
| PostGIS | SRID 4326 MySQL Spatial; explicit `ST_Longitude/ST_Latitude` and `axis-order=long-lat` |
| route substring/project | JTS projection on the actual road polyline; remaining length measured by MySQL on WGS84, in meters |
| ON CONFLICT | guarded `ON DUPLICATE KEY UPDATE`; duplicate no-op reports zero affected rows |
| FILTER / DISTINCT ON / percentile_cont | conditional aggregates / ROW_NUMBER / nearest-rank p95 over completed samples |
| queue locking | READ COMMITTED plus `FOR UPDATE SKIP LOCKED`, avoiding repeatable-read gap locks around new outbox entries |
| PostgreSQL trigram GIN | retired; accent-insensitive keyword/contains search and existing owner/status/page B-tree indexes retained |

MySQL contains-LIKE queries are not automatically index seeks. This change does not claim PostgreSQL trigram typo-ranking equivalence or production latency guarantees at arbitrary volume. Review EXPLAIN/slow queries with representative data before increasing traffic.

## Verification in the Cloud workspace

The migration copied **83 source business tables / 1,087 rows** into a MySQL schema containing those tables plus the three new financial observability tables. Counts, exact typed row checksums, spatial WKB and foreign-key relationships matched. Original source data stayed intact. A separate MySQL QA database was used for destructive rollback tests and synthetic company/contract fixtures.

Real Connector/J tests cover UUID binding, 2040 timestamps with microseconds, money above JavaScript's safe integer range, duplicate no-op counts and WGS84 axis/meter behavior. A fresh empty database completed all four MySQL migrations with Flyway 11.20.2. After cutover, all 12 configured application endpoints reported live/ready, and 31 gateway API checks returned HTTP 200. Historical validation before the V009 Chat cutover: the backend suites completed 283 tests with zero failures/errors/skips, including real MySQL and MongoDB checks; frontend suites completed 240 tests, followed by 15 affected checks after UI formatting. Six sequential warm filtered shipment-page requests took 50.5–95.1 ms in this small local dataset; this is not a load-test claim.

Current payment/Kafka/trace integration observations are documented in `PAYMENT_OBSERVABILITY.md`.

## Rollback

Before accepting writes on MySQL, a failed cutover can restart the preserved PostgreSQL artifacts against the preserved source. After MySQL has accepted writes, **do not simply switch the connection back**: freeze writers, reconcile new payment/provider events and copy/replay verified changes before restoring traffic. Keep the source backup until that recovery window has closed. Neither script silently drops or overwrites an existing target.

## V014: scoped relays and notification event inbox

Deploy V014 before starting the new application artifacts. It adds next-attempt/claim fields and indexes, notification event IDs/inbox and publication replay audit. Existing rows default to eligible PENDING with no owner; no existing payload or provider status is rewritten. Stop old relays before migrating and switching artifacts: old Shipment binaries still use the unsafe unscoped query. A code rollback must keep the schema additions and keep that old relay disabled. Do not undo inbox keys after events have been delivered.

See [Kafka/relay runbook](performance/KAFKA_DESIGN_FIXES_VI.md) for at-least-once recovery, payload limits and the separate Kafka data-volume upgrade.
