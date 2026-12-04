# Fuel consumption and CO₂ evidence

## What this release establishes

Distance × tonnes × an emission factor remains a **modelled estimate**. A completed trip, fuel invoice, route response or a successful unit test does not turn that estimate into a measurement or certification. No field accuracy of 90–99% has been established for the current fleet.

The energy workspace separates three records:

1. Immutable vehicle/container configuration, supported by an OEM document or controlled road test.
2. Scenario estimates, which never enter the measured-fuel ledger.
3. Completed-trip fuel observations, independently reviewed before inclusion in retrospective validation.

The original distance calculations no longer receive a primary-data tier merely because a trip finished. Missing factors block calculation without overwriting the last valid result. Unknown TTW/WTT boundaries stay unknown; there is no fixed percentage split or invented reduction target. Fuel bought is returned separately from fuel estimated consumed.

## Fuel model

`energy-core`, model `ROAD_LOAD_ICE_V1`, integrates segments with distinct moving, engine-on idle and engine-off periods. Input includes gross mass, speed, rolling resistance, CdA, signed grade, along-route wind, stop/start counts, cold starts and auxiliary equipment. Positive road-load energy plus acceleration energy is converted through fuel energy density and engine/drivetrain efficiency. Moving no-load, idle, cold-start and separately fuelled auxiliaries are explicit terms. Braking/downhill energy is not credited as recovered energy for a combustion truck.

Do not flatten a hilly trip into one average-grade segment or infer stop/start events from total duration. Segment resolution matters: average speed suppresses speed variation and aerodynamic losses. Use matched GPS/CAN time series or well-defined operating segments. Unknown grade, wind or stops remain disclosed assumptions. Reference air density is 1.225 kg/m³; constant efficiency, tyres, temperature, driving behaviour, sensor error and missing operating features limit the model. This is not a certified VECTO/MOVES implementation.

Fuel observation methods:

- CAN cumulative **consumed fuel**: ending counter − starting counter. Refills are not added. Counter resets require a reconciled, separate interval.
- Tank balance: opening fuel + refills − closing fuel − removals/transfers. Tank slosh, temperature, slope and sensor calibration must be controlled.
- Auxiliary engines require their own consumed-fuel counters. Unknown auxiliary fuel stays unknown.
- A receipt proves a purchase; it does not prove the trip burned that quantity.

CO₂ from approved fuel remains **calculated TTW CO₂**, not directly measured exhaust CO₂ and not lifecycle CO₂e. EPA 2025 Table 2 gives diesel 10.21 and motor gasoline 8.78 kg CO₂ per US gallon. Conversion uses 3.785411784 litres/gallon. These are reference factors, not a verified certificate for a particular Vietnamese fuel blend. WTT, CH₄/N₂O, biogenic shares and upstream emissions are outside this calculation. A 1% fuel error does not establish 1% CO₂ error; fuel carbon-factor uncertainty must also be evaluated.

## Measurement and approval flow

```mermaid
flowchart TD
  A[OEM evidence / controlled vehicle test] --> B[Immutable vehicle profile revision]
  B --> C[Trip start: fuel counter, GPS, actual payload]
  C --> D[Collect operating segments and refills/removals]
  D --> E[Trip completes with server start/end and GPS distance]
  E --> F[Submit full-trip counters and evidence]
  F --> G{Different authorised reviewer verifies source?}
  G -->|Reject| H[Retain rejected evidence]
  G -->|Approve| I[Approved main-engine TTW CO2 calculation]
  I --> J{Profile existed before trip; payload evidence; known stops/grades; distance reconciled?}
  J -->|No| K[Retain measurement; exclude from model validation]
  J -->|Yes| L[Chronological training / future holdout]
  L --> M[WAPE, bias, MAE, p95 and operating domain]
  M --> N[Retrospective validation report]
  I --> O[Correction submitted as a new observation]
  O --> G
  O --> P[Superseded labels invalidate earlier validation]
```

Submission is restricted to completed trips for the same vehicle. Drivers can submit only their own trips. Measurement timestamps cover the real trip within 120 seconds per boundary; moving/idle/off durations cover the interval within 5%. Measured payload needs a weighbridge/source reference for validation eligibility. Segment distance must reconcile with GPS distance within 5% or 100 metres, whichever is greater. Unknown operating features keep the observation out of model validation rather than falsely proving accuracy.

The submitting account cannot approve its own measurement, including case variants. Approval is serialised by trip; a unique generated key prevents two approved labels for one trip. Corrections supersede the prior label and retain history. Profile, observation content, validation and audit history are protected against modification/deletion by MySQL triggers. Actions carry the current trace ID. Role separation is a review control, not cryptographic proof that a CAN export or document is authentic; production must connect authenticated devices and control source evidence access.

## How to evaluate the 90–99% goal

Collect independent, meter-calibrated field observations across vehicle/container types, empty/loaded travel, congestion, gradients, driver shifts and auxiliary operation. Record device ID, calibration date/uncertainty, immutable raw export/location and who verified it. A narrative evidence reference alone cannot establish meter accuracy.

The default minimum is **30 training and 30 holdout trips**, using a 70/30 chronological split; normally this requires at least 100 eligible trips for each immutable profile. Trips at the same completion timestamp never straddle the split. The correction factor fits training labels only. Profiles created after a trip and observations with unreconciled essential operating data are excluded to reduce retrospective leakage. The frozen base estimate is saved before applying correction.

- WAPE = sum absolute fuel errors / sum actual fuel × 100.
- Bias = sum signed errors / sum actual fuel × 100.
- MAE is litres/trip; p95 APE describes the tail; the share within 10% is reported separately.
- `HOLDOUT_WITHIN_10_PERCENT`: WAPE ≤10%, absolute bias ≤5%, p95 APE ≤20%, all holdout actual amounts positive.
- `HOLDOUT_WITHIN_1_PERCENT`: WAPE ≤1%, absolute bias ≤0.5%, p95 APE ≤2%, all holdout actual amounts positive.
- Insufficient data yields no accuracy or correction. A missed target stays `TARGET_NOT_MET`.

A scenario applies a correction only for accepted holdout status and within the observed load/idle domain. Failed, stale and out-of-domain reports use the uncorrected model. Route forecasts with missing stop/grade/idle observations do not inherit retrospective correction. A report is scoped to that profile and observed load/idle domain. These thresholds are acceptance rules, not statistical confidence intervals, a fleet-wide guarantee or proof of future traffic predictions. A field programme must add repeated time-based evaluation, sensor uncertainty and coverage across relevant operating strata before making a customer-facing accuracy claim. Altered approved labels invalidate earlier reports immediately.

## Fuel-aware route choice

```mermaid
flowchart LR
 A[Shipment + actual selected vehicle] --> B[Versioned vehicle energy profile]
 B --> C{Traffic-aware truck/fuel provider configured?}
 C -->|No / OSRM| D[Block MIN_FUEL; disclose missing traffic]
 C -->|TomTom| E[Truck dimensions + gross mass + consumption curve]
 E --> F[Fastest / shortest / eco candidates, traffic enabled]
 F --> G[Rank by estimated litres, then duration and distance]
 G --> H[Lowest estimated fuel among returned candidates]
 H --> I[Save geometry, profile ID, model/factor and provider metadata]
 I --> J{Vehicle changed at dispatch?}
 J -->|Yes| K[Require replanning]
 J -->|No| L[Dispatch; compare actual fuel after completion]
```

The per-vehicle road-load curve includes mass, dimensions and combustion efficiencies. The TomTom auxiliary rate includes engine idling plus configured fuelled auxiliaries; idling is subtracted from the steady moving curve once to avoid double counting. Cold starts and weather are not established provider inputs. Local retrospective calibration does not validate the different TomTom algorithm and is not applied to its estimates. Traffic data may combine live and historical predictions and cannot guarantee future conditions.

`MIN_FUEL` selects the least estimated fuel **among available provider candidates**, not the global optimum over every legal road. It fails closed if the provider/fuel results are missing. Avoid-tolls/highways options remain rejected when unsupported. With OSRM, ordinary route exploration remains available with explicit missing-traffic metadata; it must not be presented as traffic-aware minimum fuel. A new selected vehicle requires recalculation.

## Operations

MySQL migration `backend/db/mysql/V005__fuel_energy_validation.sql` upgrades the existing V004 schema; run the repository Flyway migration with a tested backup. No real vehicle coefficients or measurement rows are seeded.

API prefix: `/api/v1/carbon/energy`. Paginated profile and observation reads; profile creation, scenario estimate, trip observation submission, independent review and profile validation. Reads: ADMIN/OPERATOR/DISPATCHER/SAFETY_MANAGER/ESG_AUDITOR; profile/review/validation: ADMIN/ESG_AUDITOR; observation submission: ADMIN/OPERATOR/DISPATCHER/own DRIVER. The gateway strips client-supplied identity headers before supplying verified identity. Internal service ports must remain private.

`ccadro.energy.validation-minimum-per-partition` defaults to 30 and cannot be below 10. Use the default in production. Configure `ROUTING_PROVIDER=tomtom` and a legitimate `TOMTOM_API_KEY` for provider-backed testing. `TOMTOM_BASE_URL` is trusted deployment configuration, not a request field. Never use a loopback QA stub as production traffic evidence.

Sources checked 2026-12-10:

- [US EPA 2025 GHG Emission Factors Hub, Table 2](https://www.epa.gov/system/files/documents/2025-01/ghg-emission-factors-hub-2025.pdf).
- [TomTom Calculate Route / combustion consumption model and traffic parameters](https://developer.tomtom.com/routing-api/documentation/tomtom-maps/calculate-route).
