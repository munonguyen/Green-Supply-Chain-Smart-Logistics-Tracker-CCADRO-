#!/usr/bin/env python3
"""Read-only, authenticated HTTP pagination benchmark. Never print tokens or record contents."""
import argparse
import json
import math
import os
import statistics
import time
import urllib.request


def measure(base_url, token, path, samples):
    def request():
        started = time.perf_counter()
        req = urllib.request.Request(base_url + path, headers={"Authorization": "Bearer " + token})
        with urllib.request.urlopen(req, timeout=90) as response:
            payload = response.read()
        elapsed = (time.perf_counter() - started) * 1000
        result = json.loads(payload)["result"]
        return elapsed, len(payload), len(result if isinstance(result, list) else result["content"])

    request()  # Warm the service and query plan before sampling.
    results = [request() for _ in range(samples)]
    ordered = sorted(row[0] for row in results)
    return {"p50Ms": round(statistics.median(ordered), 2),
            "p95Ms": round(ordered[math.ceil(.95 * samples) - 1], 2),
            "bytes": results[-1][1], "rows": results[-1][2], "samples": samples}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8888")
    parser.add_argument("--samples", type=int, default=10, choices=range(2, 51), metavar="2..50")
    parser.add_argument("--include-legacy", action="store_true", help="Also measure full-list compatibility endpoints")
    args = parser.parse_args()
    token = os.environ.get("CCADRO_BENCHMARK_TOKEN")
    if not token:
        parser.error("Set CCADRO_BENCHMARK_TOKEN to an authorized session token.")
    output = {}
    for resource in ("shipments", "payments"):
        root = "/api/v1/" + resource
        output[resource] = {"page": measure(args.base_url.rstrip("/"), token, root + "/page?page=0&size=20", args.samples)}
        if args.include_legacy:
            output[resource]["legacy"] = measure(args.base_url.rstrip("/"), token, root, args.samples)
    print(json.dumps(output, indent=2))


if __name__ == "__main__":
    main()
