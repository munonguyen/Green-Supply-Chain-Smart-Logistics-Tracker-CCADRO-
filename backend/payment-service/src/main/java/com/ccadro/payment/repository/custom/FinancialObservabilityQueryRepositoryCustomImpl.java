package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.pagination.JdbcPages;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class FinancialObservabilityQueryRepositoryCustomImpl implements FinancialObservabilityQueryRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public PageResult<Map<String, Object>> attempts(PageInput input, String outcome, int hours) {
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

    @Override
    public Map<String, Object> countFinancialTransition(int hours) {
        return jdbc.queryForMap(
                """
SELECT COUNT(*) AS attempts,COUNT(CASE WHEN outcome='ROLLED_BACK' THEN 1 END) AS rolled_back,
 COUNT(CASE WHEN outcome='REJECTED' THEN 1 END) AS rejected,
 COUNT(CASE WHEN outcome='DUPLICATE' THEN 1 END) AS duplicates,
 COUNT(CASE WHEN outcome='STARTED' AND NOT EXISTS(SELECT 1 FROM financial_transition t WHERE t.attempt_id=a.id) THEN 1 END) AS unfinished
FROM financial_operation_attempt a WHERE started_at>NOW()-INTERVAL ? HOUR
""",
                hours);
    }

    @Override
    public Double countFinancialOperationAttempt(int hours) {
        return jdbc.queryForObject(
                """
SELECT MAX(CASE WHEN rn=CEIL(n*0.95) THEN duration_ms END) FROM (
 SELECT duration_ms,ROW_NUMBER() OVER(ORDER BY duration_ms,id) AS rn,COUNT(*) OVER() AS n
 FROM financial_operation_attempt WHERE started_at>NOW()-INTERVAL ? HOUR AND duration_ms IS NOT NULL
) durations
""",
                Double.class,
                hours);
    }

    @Override
    public Long countFinancialTransitionForOverview(int hours) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM financial_transition WHERE created_at > CURRENT_TIMESTAMP() -"
                        + " INTERVAL ? HOUR",
                Long.class,
                hours);
    }

    @Override
    public List<Map<String, Object>> countFinancialOperationAttemptForOverview(int hours) {
        return jdbc.queryForList(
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
    }

    @Override
    public Map<String, Object> countOutboxEvent() {
        return jdbc.queryForMap(
                """
SELECT COUNT(CASE WHEN status = 'PENDING' THEN 1
             END) AS pending, COUNT(CASE WHEN status = 'FAILED_DLQ' THEN 1
                                    END) AS failed,
       UNIX_TIMESTAMP(CURRENT_TIMESTAMP() - MIN(CASE WHEN status = 'PENDING' THEN created_at
                                                END)) AS oldest_pending_seconds
FROM outbox_event
WHERE aggregate_type = 'PAYMENT_EVIDENCE'
""");
    }

    @Override
    public Map<String, Object> countPaymentEmailInbox() {
        return jdbc.queryForMap(
                """
            SELECT COUNT(CASE WHEN status IN ('PENDING', 'PROCESSING') THEN 1
                         END) AS pending, COUNT(CASE WHEN status = 'PROVIDER_ACCEPTED' THEN 1
                                                END) AS accepted,
                   COUNT(CASE WHEN status = 'REVIEW_REQUIRED' THEN 1
                         END) AS review_required, COUNT(CASE WHEN status = 'FAILED' THEN 1
                                                        END) AS failed
            FROM payment_email_inbox
            """);
    }

    @Override
    public List<Map<String, Object>> findFinancialOperationAttempt(String traceId) {
        return jdbc.queryForList(
                """
SELECT id,OPERATION,reference,from_state,to_state,outcome,error_type,started_at,completed_at,duration_ms,span_id
FROM financial_operation_attempt
WHERE trace_id=?
ORDER BY started_at,id
LIMIT 200
""",
                traceId);
    }
}
