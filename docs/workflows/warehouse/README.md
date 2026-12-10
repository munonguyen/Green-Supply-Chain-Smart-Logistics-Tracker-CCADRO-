# Warehouse → container → physical hub receipt

This implementation follows the source audit in `docs/audits/warehouse-container`. Audit observations remain a historical record; this document describes the corrective implementation. Each warehouse has one immutable authority and one customer owner. Register another warehouse code to change authority, rather than merging conflicting balances.

```mermaid
flowchart LR
  A{Inventory authority} -->|INTERNAL| B[Receive actual SKU / lot / unit]
  B --> C[Reserve available stock atomically]
  A -->|EXTERNAL| D[WMS posts goods issue]
  D --> E[Verify exact signed document and owner / shipment / container]
  C --> F[Independent loading count and scale evidence]
  E --> F
  F --> G[Preparation: current manifest and source fingerprint]
  G --> H[Departure: safety / driver / vehicle / temperature gates]
  H --> I[Internal stock issued once; external stock not deducted again]
  I --> J[Electronic ASN to hub: no physical arrival claim]
  J --> K[Physical receipt: current shipment / seal / parcels / weight / evidence]
  K --> L[AT_HUB: eligible for shipper assignment]
  K --> M[Container can complete handover and be reused]
```

## Ownership and responsibilities

- Admin registers warehouses, their customer owner and authority. The database prevents changing authority in place.
- Central operators receive internal stock, reserve it for the assigned shipment/container and resolve cancellations. The shipment customer must match the warehouse owner.
- A different authenticated operator confirms actual SKU quantities and parcel counts/weights. Declared values are not prefilled as counting results.
- Customers may view their own warehouse records and submit signed external WMS documents. They cannot post internal receipts, confirm loading or change another customer's inventory.
- Hub operators confirm physical receipt for their assigned hub; receiving is also available to central operations. A hub assignment restricts even an account carrying the canonical OPERATOR role. ASN alone never makes a parcel available to a shipper.

The current receiving operation expects the container's current manifest to go to one hub. Multi-hub split unloading needs separate partial receiving records and is deliberately rejected by this endpoint rather than silently marking all parcels received.

## Integrity and recovery

Balances use DECIMAL(18,6), retaining source SKU/lot/unit; Verdant does not invent unit conversions, barcodes, per-SKU weights or lot identities. `available = on_hand - allocated`. Expired lots cannot be allocated. Stock mutations are atomic with immutable movement/event records and carry the active request trace ID when tracing is present.

References are idempotency keys within warehouse and operation. A repeated identical request returns the recorded result; a changed body under the same reference is rejected. Reserve/load/cancel serialize on the container and warehouse; balance changes enforce nonnegative values and `allocated <= on_hand`. Postings roll back together if their audit write fails. Before departure, the current manifest must match one independently loaded source release per item, the shipment's aggregate declared weight (within its 0.01-ton precision: 5 kg rounding allowance), container payload, vehicle payload and reefer setpoint. This is a documentary/operational control; it does not establish that a real scale or sensor produced the evidence.

Preparation freezes manifest/source evidence. Departure compares the source fingerprint, runs existing safety gates and issues internal inventory in the same transaction as stage confirmation. Shared-table triggers prevent hiding or rebinding active stock through shipment/container/manifest edits. Physical hub receipt records a separate immutable handover and releases the container's inventory assignment guard for reuse, while keeping issued-stock history.

Internal cancellation releases reservations without increasing physical stock. After issue, an independent physical return with evidence increases stock by the actual returned quantity, bounded by the outstanding issued amount; retries cannot return the same quantity twice. External cancellations/returns are blocked here: a signed reversal protocol from the source WMS must be implemented before such a reversal is accepted. Expired reservations remain held until explicitly canceled, avoiding a silent release of physically loaded stock.

## External verification and deployment

`ccadro.warehouse.external-signing-keys-json` is a server-side alias-to-secret map. Provision secrets through the deployment secret store (minimum 32 UTF-8 bytes); never put them into the warehouse registration form, Git or chat. No real WMS keys have been configured in the shared environment. Unconfigured sources fail closed with HTTP 503 and the UI disables import.

`POST /api/v1/assets/warehouses/{code}/external-releases` accepts the exact JSON bytes of `WarehouseDtos.ExternalRelease` with `X-WMS-Signature` equal to hexadecimal HMAC-SHA256 over those UTF-8 bytes. The signature covers warehouse, source revision, goods-issued timestamp, reference, assigned shipment/container and every manifest/SKU/lot/unit/quantity line. Verdant retains the signed document, signature and hash; signatures are checked with constant-time comparison. Reusing a reference for changed content fails. HMAC authenticates a configured WMS source; it is not a legal digital signature or an independent verification of real warehouse activity.

The JDBC warehouse fix is on `munonguyen/QuanLyKho-JDBC-`, branch `fix/stock-transaction-integrity`, commit `b229868`. It fixes posting integrity but does not yet export signed transport goods-issue documents. A real source-side export/signing adapter, securely provisioned keys and a signed reversal protocol remain integration prerequisites. Do not register that source as INTERNAL and deduct both databases.

Apply migrations V006 and V007 through Flyway using a deployment account allowed to create triggers under MySQL binary logging; keep the application account unprivileged. Back up before migration. MySQL DDL is not transactional: if a migration fails partway, inspect and remove only newly created empty objects before Flyway repair/retry. Existing stock and legacy manifests are not automatically backfilled or marked counted. Existing prepared containers lacking source evidence are blocked from new departure confirmation until reconciled.

## API and interface

`/warehouses` in the UI provides paginated source warehouses, balances and release history, forms for stock receipts/reservation, independent load confirmation, cancellation/physical return, signed external document import and physical hub receiving. The hub portal also exposes physical receiving. In live mode the hub portal uses server results for ASN, dispatch, pickup and POD; failed requests do not create local assignment/arrival/POD success. Demonstration data remains available only to explicit demo identities.

API base `/api/v1/assets`:

| Operation | Route |
|---|---|
| Register / page warehouses | `POST /warehouses`, `GET /warehouses?page=0&size=20` |
| Page balances / receive stock | `GET /warehouses/{code}/balances`, `POST /warehouses/{code}/receipts` |
| Internal reserve / signed external issue | `POST /warehouses/{code}/releases`, `POST /warehouses/{code}/external-releases` |
| Page / inspect releases | `GET /warehouse-releases`, `GET /warehouse-releases/{id}` |
| Independent load / cancel / return | `POST /warehouse-releases/{id}/load`, `/cancel`, `/returns` |
| Physical receipt | `POST /containers/{code}/manifest-receipt` |

Page numbers start at zero; sizes are bounded at 100. Customer read queries are constrained by the authenticated customer header, not an arbitrary request parameter. Services must remain private behind the gateway, which replaces authentication headers.

## Verification

Real MySQL tests use production SQL, transaction advice and row locks, with a guarded isolated `warehouse_fix_*` database. Create the database from V001, V006 and V007, set `WAREHOUSE_TEST_URL`, `WAREHOUSE_TEST_USER`, `WAREHOUSE_TEST_PASSWORD`, then run:

```sh
mvn -f backend/pom.xml -pl asset-service -am test -Dtest=WarehouseIntegrityIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false
mvn -f backend/pom.xml -pl asset-service,hub-shipper-service,api-gateway -am package
cd frontend && npm test && npm run lint && npm run build
```

The guarded suite covers concurrent reservations, duplicate/different request bodies, rollback after forced audit failure, internal cancellation/return, source ownership, HMAC validation/replay, immutable audit/authority, frozen manifest changes, physical receiving and container reuse. These tests establish the covered invariants, not production throughput, genuine external WMS connectivity or accuracy of physical measurements.
