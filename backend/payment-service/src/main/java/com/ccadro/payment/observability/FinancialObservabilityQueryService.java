package com.ccadro.payment.observability;

import java.time.Instant;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.micrometer.core.instrument.MeterRegistry;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class FinancialObservabilityQueryService {
    private final JdbcTemplate jdbc;
    private final TelemetrySources sources;
    private final MeterRegistry meters;
    private final RuntimeProbes probes;
    private final KafkaOffsets offsets;

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> overview(int hours, ServiceActor caller) {
        if (hours < 1 || hours > 168) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var summary = jdbc.queryForMap(
                """
SELECT COUNT(*) AS attempts,COUNT(CASE WHEN outcome='ROLLED_BACK' THEN 1 END) AS rolled_back,
 COUNT(CASE WHEN outcome='REJECTED' THEN 1 END) AS rejected,
 COUNT(CASE WHEN outcome='DUPLICATE' THEN 1 END) AS duplicates,
 COUNT(CASE WHEN outcome='STARTED' AND NOT EXISTS(SELECT 1 FROM financial_transition t WHERE t.attempt_id=a.id) THEN 1 END) AS unfinished
FROM financial_operation_attempt a WHERE started_at>NOW()-INTERVAL ? HOUR
""",
                hours);
        // Nearest-rank p95 over completed durations; NULL means there are no duration samples.
        summary.put(
                "p95_ms",
                jdbc.queryForObject(
                        """
SELECT MAX(CASE WHEN rn=CEIL(n*0.95) THEN duration_ms END) FROM (
 SELECT duration_ms,ROW_NUMBER() OVER(ORDER BY duration_ms,id) AS rn,COUNT(*) OVER() AS n
 FROM financial_operation_attempt WHERE started_at>NOW()-INTERVAL ? HOUR AND duration_ms IS NOT NULL
) durations
""",
                        Double.class,
                        hours));
        summary.put(
                "committedTransitions",
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM financial_transition WHERE created_at > CURRENT_TIMESTAMP() -"
                                + " INTERVAL ? HOUR",
                        Long.class,
                        hours));
        var transitions = jdbc.queryForList(
                """
WITH attempts AS
  (SELECT OPERATION, from_state, to_state, COUNT(*) AS attempted,
          COUNT(CASE WHEN outcome = 'ROLLED_BACK' THEN 1
                END) AS rolled_back
   FROM financial_operation_attempt
   WHERE from_state IS NOT NULL
     AND started_at > CURRENT_TIMESTAMP() - INTERVAL ? HOUR
   GROUP BY OPERATION, from_state, to_state),
     commits AS
  (SELECT OPERATION, from_state, to_state, COUNT(*) AS COMMITTED
   FROM financial_transition
   WHERE created_at > CURRENT_TIMESTAMP() - INTERVAL ? HOUR
   GROUP BY OPERATION, from_state, to_state)
SELECT COALESCE(a.operation, c.operation) AS OPERATION, COALESCE(a.from_state,
                                                          c.from_state) AS from_state, COALESCE(a.to_state,
                                                                                         c.to_state) AS to_state,
       COALESCE(a.attempted, 0) AS attempted, COALESCE(a.rolled_back,
                                                0) AS rolled_back, COALESCE(c.committed,
                                                                     0) AS COMMITTED
FROM attempts AS a
LEFT JOIN commits AS c USING (OPERATION, from_state, to_state)
UNION ALL
SELECT COALESCE(a.operation, c.operation) AS OPERATION, COALESCE(a.from_state,
                                                          c.from_state) AS from_state, COALESCE(a.to_state,
                                                                                         c.to_state) AS to_state,
       COALESCE(a.attempted, 0) AS attempted, COALESCE(a.rolled_back,
                                                0) AS rolled_back, COALESCE(c.committed,
                                                                     0) AS COMMITTED
FROM attempts AS a
RIGHT JOIN commits AS c USING (OPERATION, from_state, to_state)
WHERE NOT EXISTS
    (SELECT 1
     FROM attempts AS a
     WHERE a.operation = c.operation
       AND a.from_state = c.from_state
       AND a.to_state = c.to_state)
ORDER BY CASE WHEN OPERATION IS NULL THEN 1 ELSE 0
         END, OPERATION, CASE WHEN from_state IS NULL THEN 1 ELSE 0
                         END, from_state,
         CASE WHEN to_state IS NULL THEN 1 ELSE 0
         END, to_state
""",
                hours,
                hours);
        var queues = jdbc.queryForMap(
                """
SELECT COUNT(CASE WHEN status = 'PENDING' THEN 1
             END) AS pending, COUNT(CASE WHEN status = 'FAILED_DLQ' THEN 1
                                    END) AS failed,
       UNIX_TIMESTAMP(CURRENT_TIMESTAMP() - MIN(CASE WHEN status = 'PENDING' THEN created_at
                                                END)) AS oldest_pending_seconds
FROM outbox_event
WHERE aggregate_type = 'PAYMENT_EVIDENCE'
""");
        var email = jdbc.queryForMap(
                """
            SELECT COUNT(CASE WHEN status IN ('PENDING', 'PROCESSING') THEN 1
                         END) AS pending, COUNT(CASE WHEN status = 'PROVIDER_ACCEPTED' THEN 1
                                                END) AS accepted,
                   COUNT(CASE WHEN status = 'REVIEW_REQUIRED' THEN 1
                         END) AS review_required, COUNT(CASE WHEN status = 'FAILED' THEN 1
                                                        END) AS failed
            FROM payment_email_inbox
            """);
        var failed = meters.find("verdant.observability.journal.failures").counter();
        return Map.of(
                "observedAt",
                Instant.now(),
                "windowHours",
                hours,
                "summary",
                summary,
                "transitions",
                transitions,
                "outbox",
                queues,
                "email",
                email,
                "journalFailuresSinceRestart",
                failed == null ? 0 : failed.count(),
                "kafkaPolicy",
                Map.of(
                        "ackMode",
                        "RECORD",
                        "enableAutoCommit",
                        false,
                        "syncCommits",
                        true,
                        "delivery",
                        "AT_LEAST_ONCE",
                        "maxAttempts",
                        3));
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public PageResult<Map<String, Object>> attempts(PageInput input, String outcome, int hours, ServiceActor caller) {
        if (hours < 1 || hours > 168) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String q = Objects.toString(input.getQ(), "");
        String sql =
                """
        SELECT a.*,
               CASE WHEN EXISTS
                          (SELECT 1
                           FROM financial_transition AS t
                           WHERE t.attempt_id = a.id) THEN 'COMMITTED' ELSE outcome
               END AS effective_outcome
        FROM financial_operation_attempt AS a
        WHERE started_at > CURRENT_TIMESTAMP() - INTERVAL :hours HOUR
          AND (:outcome = ''
               OR outcome = :outcome)
          AND (:q = ''
               OR LOWER(COALESCE(reference, '')) LIKE LOWER(:search) ESCAPE '!'
               OR LOWER(COALESCE(trace_id, '')) LIKE LOWER(:search) ESCAPE '!')
        """;
        return JdbcPages.query(
                jdbc,
                sql,
                "started_at DESC,id DESC",
                Map.of(
                        "hours",
                        hours,
                        "outcome",
                        Objects.toString(outcome, ""),
                        "q",
                        q,
                        "search",
                        "%" + JpaPages.escape(q) + "%"),
                input);
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> health(ServiceActor caller) {
        return probes.snapshot();
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> kafka(ServiceActor caller) {
        return offsets.snapshot();
    }

    @Transactional(readOnly = true, propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> latency(ServiceActor caller) {
        return sources.latency();
    }

    @Transactional(readOnly = true, propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> trace(String traceId, ServiceActor caller) {
        if (!traceId.matches("[a-f0-9]{32}") || traceId.equals("0".repeat(32)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trace ID phải là 32 ký tự hex");
        var timeline = jdbc.queryForList(
                """
SELECT id,OPERATION,reference,from_state,to_state,outcome,error_type,started_at,completed_at,duration_ms,span_id
FROM financial_operation_attempt
WHERE trace_id=?
ORDER BY started_at,id
LIMIT 200
""",
                traceId);
        return Map.of(
                "traceId",
                traceId,
                "business",
                timeline,
                "trace",
                sources.trace(traceId),
                "logs",
                sources.logs(traceId));
    }
}
