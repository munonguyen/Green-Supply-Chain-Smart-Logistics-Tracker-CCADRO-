# Supported platform and compatibility migration

The previous public Spring Framework 6.2 line still had critical advisories in the scanner database dated 2026-12-10. Updating only Boot 3 patch releases did not clear the release gate. All backend modules therefore move together to Spring Boot **4.0.10**, Spring Cloud **2025.1.5** and springdoc **3.0.3**, retaining Java 17. The resolved platform includes Framework 7.0.11, Netty 4.2.20.Final and Tomcat 11.0.27.

This is a coordinated backend upgrade, not a standalone Gateway jar swap. Roll back the complete application image set together. Database migrations are unchanged by the platform migration.

## Compatibility choices

- Boot's official `spring-boot-jackson2` compatibility module preserves existing `com.fasterxml.jackson` DTOs, geometry mixins and payment contracts. Both HTTP codecs and message converters explicitly prefer Jackson 2. Mixins use the module's `org.springframework.boot.jackson2.JsonMixin`. This module is deprecated; migrating DTOs and financial document integrations to Jackson 3 remains follow-up work.
- Boot 4's modular RestClient, WebClient, Kafka, tracing and test starters are explicit. Health contributors, Kafka/JDBC properties, MongoDB configuration and servlet test annotations use their new packages. MongoDB connection URI uses `spring.mongodb.uri`.
- Gateway properties use `spring.cloud.gateway.server.webflux`. Websocket handshakes use the same exact-origin allowlist as HTTP CORS; Gateway 5 independently denies unconfigured cross-origin upgrades.
- Gateway observations use `gateway.upstream.requests`, avoiding Prometheus label-set collisions with the Identity HTTP client's `http.client.requests`. Their high-cardinality fields are empty so URL query tickets do not enter exported Gateway spans. Do not enable raw request/Netty wire logging.
- Direct security exceptions are retained in independently buildable module POMs: Jackson 2 BOM 2.21.9, Bouncy Castle 1.87, httpcore5 5.4.4, snappy-java 1.1.10.12, Guava 33.8.0-jre and XStream 1.4.21. Boot manages the coordinated Spring/Netty/Tomcat versions.
- The retired `org.lz4` dependency is replaced by `at.yawk.lz4:lz4-java:1.15.0`. A Kafka LZ4 framing test round-trips a Vietnamese financial event through Kafka's actual compression adapter. It does not assert broker durability.

## Security evidence and limits

`evidence/security-summary.json` scans the resolved compile/runtime/provided graph across the entire backend, excludes test dependencies and records the scanner image and vulnerability database timestamp. The final local run downloaded the current database and includes classified native Netty artifacts; CI downloads the current database and independently fails on Critical/High or detected source secrets. An inventory scan is neither exploitability validation nor a container OS scan.

Six Medium findings remain in the measured inventory: Nimbus JOSE 9.37.3, OpenTelemetry 1.55.0 and Apache HttpClient 4/5 dependencies. They are visible in the evidence; no blanket ignore list or VEX suppression is applied. They require their own compatibility checks before further overrides.

Full backend verification, real Redis quota tests, Mongo-backed chat tests, real IAM/business HTTP regression and isolated HA/recovery checks are described in `REAL_STACK.md` and `STATUS.md`. Successful local checks do not establish production firewall, TLS/mTLS, multi-region DR, truck-road suitability, provider settlement or accurate measured CO2.
