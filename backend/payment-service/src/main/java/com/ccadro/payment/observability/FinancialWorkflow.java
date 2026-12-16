package com.ccadro.payment.observability;

import java.util.*;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import io.micrometer.core.instrument.*;
import io.micrometer.tracing.Tracer;

/** Attempt journal has a separate bounded pool; committed edges share the money transaction. */
@Component
public class FinancialWorkflow {
    private final JdbcTemplate business;
    private final FinancialJournal journal;
    private final MeterRegistry meters;
    private final Tracer tracer;
    private final String service;
    private final ThreadLocal<Attempt> active = new ThreadLocal<>();

    public FinancialWorkflow(
            JdbcTemplate business,
            FinancialJournal journal,
            MeterRegistry meters,
            Tracer tracer,
            @Value("${spring.application.name}") String service) {
        this.business = business;
        this.journal = journal;
        this.meters = meters;
        this.tracer = tracer;
        this.service = service;
    }

    public Attempt begin(String operation, String reference) {
        var span = tracer.currentSpan();
        var attempt = new Attempt(
                UUID.randomUUID(),
                operation,
                reference,
                span == null ? null : span.context().traceId(),
                span == null ? null : span.context().spanId());
        journal.update(
                "INSERT INTO"
                        + " financial_operation_attempt(id,service_name,operation,reference,trace_id,span_id)"
                        + " VALUES(?,?,?,?,?,?)",
                attempt.id,
                service,
                operation,
                reference,
                attempt.traceId,
                attempt.spanId);
        meters.counter("verdant.financial.operations", "operation", operation, "outcome", "ATTEMPTED")
                .increment();
        return attempt;
    }

    public Attempt enter(Attempt attempt) {
        Attempt previous = active.get();
        active.set(attempt);
        return previous;
    }

    public void restore(Attempt previous) {
        if (previous == null) active.remove();
        else active.set(previous);
    }

    public void transition(String reference, String from, String to) {
        Attempt attempt = active.get();
        if (attempt == null) return;
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Financial transitions require an active transaction");
        attempt.reference = reference;
        attempt.from = from;
        attempt.to = to;
        journal.update(
                "UPDATE financial_operation_attempt SET reference=?,from_state=?,to_state=? WHERE id=?",
                reference,
                from,
                to,
                attempt.id);
        business.update(
                """
        INSERT INTO financial_transition (id,
                       attempt_id, reference, OPERATION, from_state, to_state, trace_id)
        VALUES (?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY
        UPDATE id=financial_transition.id
        """,
                UUID.randomUUID(),
                attempt.id,
                reference,
                attempt.operation,
                from,
                to,
                attempt.traceId);
        meters.counter(
                        "verdant.financial.transition",
                        "operation",
                        attempt.operation,
                        "from",
                        tag(from),
                        "to",
                        tag(to),
                        "outcome",
                        "ATTEMPTED")
                .increment();
    }

    public void reference(String reference) {
        var attempt = active.get();
        if (attempt != null) {
            attempt.reference = reference;
            journal.update("UPDATE financial_operation_attempt SET reference=? WHERE id=?", reference, attempt.id);
        }
    }

    public void duplicate() {
        var attempt = active.get();
        if (attempt != null) attempt.duplicate = true;
    }

    public void finish(Attempt attempt, boolean committed, Throwable error) {
        String outcome = error != null
                ? (attempt.from == null ? "REJECTED" : "ROLLED_BACK")
                : attempt.duplicate
                        ? "DUPLICATE"
                        : attempt.from == null ? "COMPLETED" : committed ? "COMMITTED" : "ROLLED_BACK";
        double elapsed = (System.nanoTime() - attempt.started) / 1000000.0;
        journal.update(
                "UPDATE financial_operation_attempt SET"
                        + " outcome=?,completed_at=now(),duration_ms=?,error_type=? WHERE id=?",
                outcome,
                elapsed,
                error == null ? null : error.getClass().getSimpleName(),
                attempt.id);
        meters.counter("verdant.financial.operations", "operation", attempt.operation, "outcome", outcome)
                .increment();
        if (attempt.from != null)
            meters.counter(
                            "verdant.financial.transition",
                            "operation",
                            attempt.operation,
                            "from",
                            tag(attempt.from),
                            "to",
                            tag(attempt.to),
                            "outcome",
                            outcome)
                    .increment();
        meters.timer("verdant.financial.operation.duration", "operation", attempt.operation, "outcome", outcome)
                .record((long) (elapsed * 1000000), java.util.concurrent.TimeUnit.NANOSECONDS);
        LoggerFactory.getLogger("financial.workflow")
                .info(
                        "event=financial.operation operation={} attempt_id={} outcome={} duration_ms={}"
                                + " error_type={}",
                        attempt.operation,
                        attempt.id,
                        outcome,
                        elapsed,
                        error == null ? "none" : error.getClass().getSimpleName());
    }

    private String tag(String state) {
        return Set.of("NONE", "PENDING", "PAID", "REFUNDED", "NET30_CREDIT", "CANCELLED")
                        .contains(state)
                ? state
                : "OTHER";
    }

    public static final class Attempt {
        public final UUID id;
        public final String operation, traceId, spanId;
        public String reference, from, to;
        public boolean duplicate;
        final long started = System.nanoTime();

        Attempt(UUID id, String operation, String reference, String traceId, String spanId) {
            this.id = id;
            this.operation = operation;
            this.reference = reference;
            this.traceId = traceId;
            this.spanId = spanId;
        }
    }
}
