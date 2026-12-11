# Verification evidence

Current platform/workflow evidence: `backend-release.json`, `business-e2e.json`, `chat-e2e.json`, `security-summary.json`, `waf-audit.json`, `database-restore.json`, `redis-ha.json` and `dns-rotation.json`. Runtime fixture results are in `ha-acceptance.json`, `registry-failover.json`, `redis-restore.json`, `k6-summary.json` and `zap-summary.json`.

The full backend run collected 331 tests: 318 passed and 13 opt-in MySQL/warehouse tests skipped. A focused Gateway rerun adds the Redis socket recovery test. Business checks use real Java services, IAM, MySQL, MongoDB and Redis, with an attributed OSRM replay, synthetic GPS/checklists and sandbox payment callbacks. The separate controlled HA fixture uses synthetic business upstreams.

`manifest.json`, `build-summary.json`, `backend-test-results.txt`, `frontend-test-results.txt`, `runtime-results.txt`, `metrics.json` and `tracing.json` retain the earlier b5ef5d6-era baseline and must not be interpreted as the final implementation revision. Current CI checks and artifacts are linked from PR #2; CI removes inherited generated JSON before producing each job's evidence.

k6 covers only one VU for 20 seconds; ZAP is passive coverage of two public fixture endpoints. All failover/restore timings are local observations, not SLAs, zero-loss guarantees or region recovery. Raw runtime/secret logs, credentials and backup keys stay outside Git. The dependency inventory scan is not an exploitability assessment or image OS scan. See `../STATUS.md` for remaining deployment gates.
