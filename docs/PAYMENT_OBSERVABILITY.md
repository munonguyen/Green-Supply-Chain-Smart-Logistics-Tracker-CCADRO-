# Payment workflow and observability

## Business boundaries

Company registration is a separate form/review process. It establishes the enterprise relationship and partnership agreement. Each transport job then has its own issued contract and signed-return review. Uploading a PDF or matching its hash does not establish that a legal signature is authentic. Current approval remains **manual independent review**; no certificate-provider integration is claimed.

```mermaid
flowchart LR
 A[Company registration form] --> B[Enterprise and authority review]
 B --> C[Partnership agreement approved]
 C --> D[Transport job contract emailed]
 D --> E[Customer returns signed contract]
 E --> F[Independent review of document and signing authority]
 F -->|Approved and price unchanged| G[Invoice and PayOS checkout]
 F -->|Rejected| E
 G --> H[Signed webhook and provider reconciliation]
 H -->|Amount, order and owner match| I[Atomic PAID + evidence + outbox]
 I --> J[Kafka evidence event]
 J --> K[Durable notification inbox]
 K --> L[Email provider]
 L --> M[Versioned status callback]
```

The customer payment UI displays the canonical server amount and contract gate. It fetches PDFs only when requested. PayOS return redirects are not payment proof. Provider acceptance and delivery are separate states; sandbox mode is not shown as delivered mail.

## Kafka policy selected

Financial consumers use **AckMode.RECORD**, `enable.auto.commit=false`, `syncCommits=true` (bounded commit timeout), at-least-once delivery and idempotent inboxes. A database transaction must commit before the listener returns. Email HTTP delivery happens in a worker after durable claim, rather than in the Kafka listener.

```mermaid
sequenceDiagram
 participant P as Payment DB
 participant O as Outbox worker
 participant K as Kafka
 participant C as Notification listener
 participant N as Notification DB
 participant W as Email worker
 participant E as Email provider
 P->>P: Commit PAID, immutable evidence, outbox
 O->>K: Publish stable event ID, W3C parent
 K-->>O: Broker acknowledgement
 O->>P: Mark outbox published
 K->>C: Record
 C->>N: Insert inbox if absent
 N-->>C: Transaction committed
 C-->>K: Listener returns; synchronous record offset commit
 W->>N: Claim pending item and commit claim
 W->>E: Send with stable idempotency key
 E-->>W: Accepted or ambiguous/error
 W->>N: Persist status and durable callback flag
 W->>K: Publish versioned status callback
 K->>P: Apply only newer, non-regressing state
```

Transient listener failures receive bounded retries (three deliveries). Permanently invalid records go to DLT without repeated business execution. DLT publication must receive broker acknowledgement; recovery metadata is persisted before acknowledging the original record. A DLT send/recovery failure leaves the original uncommitted. DLT publication itself can repeat after a crash; original topic/partition/offset is the recovery identity.

`commitAsync` is not used: the simpler synchronous path makes financial recovery easier to reason about. Broker acknowledgement and synchronous offset commit do **not** create exactly-once email or exactly-once external payments. Ambiguous provider results require review before resend. Development uses one broker; production durability needs an appropriate replica/ISR policy and failure testing.

## Attempts and committed results

`financial_operation_attempt` uses a separate bounded autocommit pool, outside the money transaction. An attempted transition therefore remains visible if the invoice/payment transaction rolls back. `financial_transition` is inserted in the same transaction as the financial change and is the committed business ledger.

Metrics separate attempts, attempted edges, committed edges, rollback, rejection and duplicate handling. IDs are not metric labels. Journal write failures increment `verdant.observability.journal.failures` and emit a structured error. The money transaction remains available if observational journaling fails; in that case the dashboard explicitly warns that attempt coverage is incomplete. A process crash can leave STARTED/unknown attempts; an unfinished record is not silently counted as rollback. Counters reset with the process; ledger/journal rows do not.

## Three diagnostic questions

| Question | Signal and scope |
|---|---|
| Is this instance alive? | `/livez`: application liveness state, independent of DB/Kafka failure |
| Can it accept work? | `/readyz`: readiness state plus the service's synchronous database (SQL or Mongo); gateway checks Redis |
| How far has slowness spread? | Prometheus request histograms, rates, errors, configurable thresholds; p95 is not an average |
| Where did one request go? | W3C traceparent across gateway, services, outbox, Kafka and workers; Tempo waterfall plus Loki logs and durable business events |

The gateway has a separate loopback management port when configured; public gateway actuator routes remain blocked. Admin-only `/api/v1/payments/observability/{overview,attempts/page,health,latency,kafka}` and `/traces/{traceId}` expose bounded metadata. The customer journey API is owner-scoped. Probe sampling observes configured endpoints, not an entire cluster or all replicas.

Structured logs contain service, UTC time, level, trace/span IDs and normalized route/status/duration. Request bodies, URL queries, credentials and contract/PDF payloads are excluded/redacted. Exception types, cause types and stack locations remain available. Scheduled work restores the originating trace from persisted metadata. Trace ID correlates work; duration comes from timed spans/metrics, not the ID itself.

The bounded local stack in `infra/observability` includes OTel Collector, Tempo, Prometheus, Loki and Alloy. Configure the URLs through `CCADRO_OBSERVABILITY_{PROMETHEUS,TEMPO,LOKI}_URL`. Collection/exporter failures appear as unavailable sources; the UI does not substitute missing data with zero. Local retention is 24 hours and sampling is 100% for development; production retention/access/sampling need environment-specific settings. No PDF/document values should enter these stores.

## Recorded integration checks

On a disposable MySQL 8.4 QA copy, with loopback PayOS/email **stubs** and isolated Kafka topics:

- A database trigger forced the PAID update to fail: invoice remained PENDING, committed PAID edges remained zero, and one ROLLED_BACK attempt survived.
- Retrying the same reconciled webhook succeeded. Five concurrent duplicate callbacks produced exactly one committed PAID edge, one evidence record, one outbox and one email provider attempt.
- Provider state became PROVIDER_ACCEPTED, not DELIVERED. An old versioned callback did not regress it.
- Malformed evidence was published to DLT and recovery metadata persisted. A unit test additionally proves failed DLT publication cannot acknowledge the source record.
- The paid trace contained 13 linked spans across gateway, payment, provider reconciliation, outbox, Kafka, notification/email and callback consumer. Loki returned correlated structured records; Prometheus returned live samples. These observations prove this controlled path, not production broker/provider availability.
- Desktop (1440px) and mobile (390px) browser checks found no JavaScript errors or horizontal page overflow. Screenshots stay outside Git.

The controlled mail check used small fixture PDFs. PDFs are still carried inline in the evidence event; production attachment sizes must be tested against broker/request limits and worker memory before rollout. This change does not claim large-document or broker-failover load validation.

Real PayOS merchant credentials, company email sender configuration and legally appropriate signature verification remain prerequisites for live use. No real customer payment or external email was sent by these checks.

References: [Spring Kafka record acknowledgement](https://docs.spring.io/spring-kafka/reference/kafka/receiving-messages/message-listener-container.html), [DLT recovery](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html), [Spring Boot probes](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html), [OpenTelemetry traces](https://opentelemetry.io/docs/concepts/signals/traces/).
