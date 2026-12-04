# Verification record — 2026-12-10

This record verifies software behaviour, not fleet fuel/CO₂ accuracy.

- Complete backend reactor build and tests passed. Latest reports after the targeted changes: 301 tests, 292 passed, 9 skipped (7 optional chat integration cases, 2 optional connector integration cases). No failed tests.
- Frontend: 52 test files, 240 tests passed; ESLint and production build passed. Vite retains the existing warning about large output chunks.
- MySQL 8.4: upgraded a separate copy of the V004 application database through V005 with Flyway. After QA passed, backed up the working database and applied the same migration. No operational vehicle coefficients or fuel measurements were seeded.
- 22 controlled HTTP checks passed: profile revision conflict, scenario congestion/headwind effects, forbidden customer access, unrelated-driver rejection, negative/reset counter rejection, receipt rejection, independent approval, repeat-approval rejection, correction supersession, insufficient-data validation, paginated reads, route selection and trace headers. SQL guards rejected evidence edits/deletion and retained exactly one approved observation per trip.
- A separate correction test invalidated a validation report referencing the superseded label, removed the usable correction factor, and preserved the original immutable report.
- A loopback TomTom contract stub received the selected truck's mass, dimensions, consumption curve and traffic parameters. Its deliberately synthetic candidates were 50 km / 31 L, 55 km / 29 L and 60 km / 25 L; `MIN_FUEL` returned 60 km / 25 L first. This is not evidence of real traffic or provider accuracy.
- Synthetic scenario only: a 28 t gross truck over 40 km / 60 moving minutes used 9.3737 L in the free-flow test; adding 30 engine-on idle minutes and 25 stop/starts used 13.7264 L; a 10 m/s headwind case used 13.0490 L. These are model outputs, not measured fleet performance.
- Headless Chromium exercised the real UI and API at 1440 px desktop and 390 px mobile widths: evidence workspace, scenario calculation, trip observation list and reference catalogue. No JavaScript page errors or horizontal document overflow were observed. Images stayed outside Git.
- Updated shipment, routing, carbon and gateway services passed readiness checks. The gateway exposes readiness/Prometheus on its dedicated loopback management listener while public `/actuator` remains hidden; a socket-address regression test rejects spoofed Host/forwarded-port headers. Thirty-one existing authenticated API/probe smoke checks returned HTTP 200.

Current working data has **zero energy profiles and zero fuel observations**. Real-world 90–99% accuracy has therefore not been established. Production traffic-aware fuel routing still requires a legitimate provider account/key and evidenced vehicle profiles. Authenticated, calibrated CAN/OBD or reconciled tank-balance measurements and independent field holdouts are prerequisites for accuracy claims.

## Re-run

From the repository root:

```sh
mvn -f backend/pom.xml test
cd frontend
npm run lint
npm test -- --run
npm run build
```

Use Java 17 and the project's configured Maven installation/settings. Optional integration tests require their documented isolated test-store environment variables. Run database migrations only after a backup and QA verification. The HTTP/GUI exercise above used a separate disposable database and a loopback provider stub; never promote its synthetic labels or estimates into operational records.
