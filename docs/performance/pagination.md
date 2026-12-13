> **Historical PostgreSQL evidence.** The measurements, trigram indexes and migrations below predate the MySQL migration. They do not establish current MySQL performance or concurrent-user capacity. See the [current MySQL search/concurrency audit](QUERY_CONCURRENCY_REVIEW_VI.md) and its raw evidence.

# Server pagination and query latency

## Contract

List routes append `/page` to their existing resource URL and return:

```json
{"code":1000,"result":{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0,"hasNext":false}}
```

- Zero-based page, default 20 rows, maximum 100. Negative pages, invalid numbers, overflow and search strings longer than 200 characters return HTTP 400.
- Search, ownership, status and deletion predicates execute before pagination. SQL values are bound; resource names, columns and sort expressions come from server code.
- Stable order: creation time descending, then immutable ID descending. Carbon exports use export time. Workflow findings use severity, observation time, category and reference.
- Count and rows use the same predicates and a repeatable-read transaction. Separate HTTP requests can observe newly committed rows; offset pagination does not promise a frozen dataset across multiple requests. Chat history retains its existing cursor pagination.
- Normalized, generated search documents use trigram indexes. `%`, `_` and backslashes are escaped as literal search input. Shipment search also resolves indexed container matches before selecting shipments.
- Customer ownership and Hub boundaries are enforced using authenticated gateway claims. The gateway strips caller-supplied identity headers. Driver container scope is preserved.

## Coverage

Server-paged resources: users, companies, branches, staff, recruitment applications, company onboarding, Hub accounts, Hub audit logs, vehicles, drivers, containers, shipments, trips, incidents, payments, contracts, operational notifications, carbon report exports, business email jobs, workflow findings and the customer's assigned driver directory.

Frontend controls are shared across the administrative dashboard and organization screens, recruitment, account and Hub IAM screens, shipment and operation selection screens, container management, customer orders/containers/drivers/payments/contracts, contract review, company onboarding, email jobs and workflow findings. Catalog pickers for company assignment and staff branches load searchable pages when opened.

The admin and dispatch dashboards read aggregate scalars and the currently selected table rather than fetching every historical list. Dispatch readers receive only operational counts and tabs, without financial or identity aggregates. Company/branch member counts and staff branch labels are batched per page. Financial links fetch the latest records only for the visible shipment codes. Payment summaries aggregate in SQL. A valid empty fleet query no longer triggers a scan of all historical trips.

Small permission/fuel-type configuration catalogs and live map/SSE feeds keep their existing contracts. Compatibility list endpoints remain available for existing integrations and workflows; they are not silently truncated to the first page. Specialized legacy workflows that still call those endpoints retain their existing loading behavior. This change does not claim that every legacy selector or operational read model has become bounded.

## Deployment

Run Flyway migrations V067 and V068 before starting the updated services. Generated search columns are database-managed and excluded from API DTOs. These migrations add stored columns and indexes; account for table locks when scheduling a deployment with substantially larger production tables.

Build a service together with the shared module:

```sh
cd backend
mvn -pl shipment-service -am package
```

The generic Dockerfile now uses the backend reactor as its build context:

```sh
docker build -f backend/Dockerfile --build-arg SERVICE=shipment-service backend
```

## Verification

QA uses a separate database cloned from the development schema, augmented with 30,000 synthetic shipments and 30,000 synthetic payments split between two owners. No performance fixtures or screenshots are committed. The main database contains no `PERF-*` fixtures.

Checks include invalid page arguments, adjacent pages without duplicate IDs, full totals, literal wildcards, accent folding, deletion filters, customer isolation, spoofed headers, inferred payment ownership and filtered workflow findings. Frontend tests cover filter reset, stale request cancellation, last-page deletion, errors/retry and selecting/searching a later catalog page.

Initial measurements below are local HTTP measurements through the gateway, one warmup and seven sequential samples, collected on the same QA dataset. They include authentication, serialization and transfer. p95 here is the largest of seven observations; these are not production SLOs or a concurrent load test.

| Resource | Legacy p50 | Page p50 | Legacy p95 | Page p95 | Legacy bytes | Page bytes |
|---|---:|---:|---:|---:|---:|---:|
| Shipments | 1,066.49 ms | 124.94 ms | 1,857.34 ms | 261.25 ms | 20,199,124 | 14,418 |
| Payments | 1,384.03 ms | 91.17 ms | 1,996.55 ms | 116.87 ms | 29,651,410 | 21,109 |

Each page contains 20 rows; legacy responses contained over 28,000 active rows. PostgreSQL `EXPLAIN (ANALYZE, BUFFERS)` confirms index use: owner shipment page 0.171 ms; trigram payment lookup 1.721 ms in this QA run. Count queries still have work proportional to the matching set; very deep offsets should use a cursor in a future API contract when required.

Reproduce HTTP measurements using an authorized token in an environment variable:

```sh
python scripts/benchmark-pagination.py --base-url http://127.0.0.1:8888 --samples 10 --include-legacy
```

The script reads `CCADRO_BENCHMARK_TOKEN` and emits only timings, byte counts and row counts.

Validation at completion: 219 backend tests (zero failures/errors); the full frontend suite passed 234 tests, followed by the updated seven pagination tests and 17 affected shipment, organization and contract-flow tests. Lint and production build pass. QA HTTP ownership/pagination checks pass, and desktop/mobile browser checks report no JavaScript page errors or mobile document overflow. All 12 primary runtime services report healthy.
