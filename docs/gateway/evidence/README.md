Local verification evidence

The manifest identifies the tested implementation commit and Gateway jar. The next commit adds evidence without changing implementation.

Backend: 40 tests, no skips; frontend: 262 tests plus lint and build; runtime: 32 controlled cases. The lab uses real Gateway, Eureka, Redis and blocking official CRS with synthetic upstreams, not real business or Socket.IO E2E.

Registry and Redis files record isolated outage/restore drills. k6 is only 1 VU for 20 seconds, with latencies in milliseconds. ZAP is passive coverage of two public fixture JSON endpoints only. Critical/high dependency advisories block release and are not claims of exploitability. Image OS and test/development dependencies are outside the scan scope.

Raw runtime/secret scanner logs and proxy settings are excluded. Remote CI must be inspected on the PR; no remote pass is claimed by these local results.
