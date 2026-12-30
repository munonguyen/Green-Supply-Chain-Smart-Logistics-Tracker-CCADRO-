# Synthetic examples and field collection templates

`carbon-scenarios.json` is an exported synthetic scenario snapshot. Its fourteen checks are not additional tests in the current JUnit/Vitest totals and are not observations from a real vehicle. It illustrates how congestion, headwind, grade and auxiliary load change the model output. Current executable regression checks live in `backend/energy-core/src/test`.

Start field collection with the two header-only CSV templates. Collect the actual payload, calibrated fuel counters or tank balance, refills and removals, device identity, timestamped GPS/CAN segments, idle time, road grade, stops and auxiliary consumption. Preserve immutable source exports and independent reviewer identity. Do not fill missing measurements with the scenario values.

See [fuel and CO₂ validation](../FUEL-AND-CO2-VALIDATION.md) for units, reconciliation gates, uncertainty and the chronological holdout protocol. No 90–99% field-accuracy claim has been established.
