# Verified logistics workflows

Account administration retains four business groups: `ADMIN`, `OPERATOR`, `DRIVER`, `CUSTOMER`. Operational profiles such as dispatcher, safety reviewer, ESG auditor and hub staff retain narrower grants. Grouping profiles under `OPERATOR` does not give every operator finance or KYC approval powers.

## Customer: onboarding, then a contract for each job

```mermaid
flowchart TD
  A[Register customer account] --> B[Submit business registration and authority documents]
  B --> C[Administrator checks registry, representative and independent contact]
  C --> D{Business verified?}
  D -->|No| E[Retain rejected submission and reasons]
  E --> B
  D -->|Yes| F[Link customer account to verified company]
  F --> G[Official cooperation agreement / eligible master agreement]
  G --> H[Create a transport job and agree its commercial terms]
  H --> I[Issue and email that job's frozen contract PDF]
  I --> J[Customer signs and returns the contract copy]
  J --> K[Check returned content and signer authority independently]
  K --> L{Approved copy and current contract price?}
  L -->|No| M[Request correction; keep payment blocked]
  M --> J
  L -->|Yes| N[Open the existing invoice through PayOS or configured VNPay]
  N --> O[Await verified server callback and reconciliation]
  O --> P[Payment evidence and confirmation email queued]
```

The business-document form belongs to onboarding. It is not a substitute for checking the returned signed copy of each transport contract. Payment confirmation is distinct from contract approval and delivery acceptance.

## Operator: inventory authority and dispatch

```mermaid
flowchart TD
  A[Register warehouse with one inventory authority] --> B{Authority}
  B -->|Internal| C[Receive stock and reserve available quantities]
  B -->|External customer warehouse| D[Verify signed external issue document and replay identity]
  C --> E[Bind issue lines to shipment and container manifest]
  D --> E
  E --> F[Independent checker confirms actual loading and seal]
  F --> G[Match cargo, weight, quantities and preparation fingerprint]
  G --> H[Select eligible vehicle and driver]
  H --> I[Plan an active route for that selected vehicle]
  I --> J[Atomically reserve assets, register scheduled trip and dispatch order]
  J --> K[Complete container departure controls]
  K --> L[Driver performs final departure checks]
  J -->|Any transaction failure| R[Rollback reservation, trip, order and success outbox]
```

Internal and external inventory are both supported, but never counted as two stock sources for the same warehouse. A hub physical receipt and a carrier dispatch document remain separate records. See the detailed [warehouse workflow](warehouse/) for cancellation and physical returns.

## Driver: departure, telemetry and delivery

```mermaid
flowchart TD
  A[Assigned driver opens own scheduled trip] --> B[Check dispatch, licence, pre-trip inspection and departure controls]
  B --> C{All server gates pass?}
  C -->|No| D[Remain scheduled; show rejection]
  C -->|Yes| E[Start trip and record server start time]
  E --> F[Receive GPS packets for current trip, vehicle and route]
  F --> G{Chronology, coordinates, speed and implied movement valid?}
  G -->|No| H[Reject malformed packets; retain representable failures without distance or arrival credit]
  G -->|Yes| I[Accumulate accepted GPS path and assess destination geofence]
  I --> J[At destination, capture named recipient and actual signature image]
  J --> K[Authorize trip and derive distance, payload and vehicle data on server]
  K --> L[Tracking confirms completed trip]
  L --> M[Commit POD and versioned carbon accounting]
  M --> N[Container verifies committed POD and completed trip]
  N --> O[Confirm container delivered and release eligible equipment]
  L -->|POD transaction fails| P[Show pending proof stage; retry identical submission]
  P --> K
  M -->|Container confirmation fails| Q[Keep POD; retry container confirmation]
  Q --> N
```

The current Tracking → POD boundary is recoverable, not globally atomic. No browser error branch is allowed to fabricate a successful delivery. A signature image is delivery evidence; the UI does not label it a certified digital signature.

## Administration, audit and financial notification

```mermaid
sequenceDiagram
  participant U as Customer
  participant G as Payment gateway
  participant P as Payment service
  participant DB as MySQL
  participant K as Kafka
  participant N as Notification service
  participant E as Email provider
  U->>G: Complete hosted payment
  G->>P: Signed server callback
  P->>P: Verify signature and provider-specific fields
  P->>DB: Lock invoice; check order, amount, approved contract and reference uniqueness
  alt Eligible and reconciled
    P->>DB: Commit PAID + receipt + audit + evidence + outbox
    P-->>G: Provider-specific acknowledgement
    P->>K: Relay committed outbox event with trace context
    K->>N: Deliver event
    N->>DB: Persist inbox / idempotency identity
    N->>E: Send archived confirmation content
    E-->>N: Provider acceptance or failure
    N->>DB: Persist delivery attempt and provider status
    N-->>K: Acknowledge after durable handling
  else Duplicate callback
    P-->>G: Acknowledge without another money transition or evidence event
  else Invalid or conflicting callback
    P-->>G: Reject / require reconciliation; do not mark paid
  end
```

Administrators independently review company and contract evidence; auditors read their permitted scope. An operator's business group alone is not authorization to approve financial evidence. The email provider's acceptance is not proof that a recipient has received or read the email. Failed asynchronous delivery must remain visible for retry and investigation.
