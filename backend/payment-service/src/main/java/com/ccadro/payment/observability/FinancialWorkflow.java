package com.ccadro.payment.observability;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.ccadro.payment.repository.custom.FinancialWorkflowRepositoryCustom;

import io.micrometer.core.instrument.*;
import io.micrometer.tracing.Tracer;

/** Attempt journal has a separate bounded pool; committed edges share the money transaction. */
@Component
public class FinancialWorkflow {
    private final FinancialWorkflowRepositoryCustom queries;

    private final MeterRegistry meters;
    private final Tracer tracer;
    private final String service;
    private final ThreadLocal<Attempt> active = new ThreadLocal<>();

    public FinancialWorkflow(
            FinancialWorkflowRepositoryCustom queries,
            MeterRegistry meters,
            Tracer tracer,
            @Value("${spring.application.name}") String service) {
        this.queries = queries;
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
        queries.insertFinancialOperationAttempt(
                attempt.id, service, operation, reference, attempt.traceId, attempt.spanId);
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
        queries.updateFinancialOperationAttempt(reference, from, to, attempt.id);
        queries.insertFinancialTransition(
                UUID.randomUUID(), attempt.id, reference, attempt.operation, from, to, attempt.traceId);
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
            queries.updateFinancialOperationAttemptForReference(reference, attempt.id);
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
        queries.updateFinancialOperationAttemptForFinish(
                outcome, elapsed, error == null ? null : error.getClass().getSimpleName(), attempt.id);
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
                .record((long) (elapsed * 1000000), TimeUnit.NANOSECONDS);
        LoggerFactory.getLogger("financial.workflow")
                .atInfo()
                .addKeyValue("event.action", attempt.operation)
                .addKeyValue("event.outcome", outcome)
                .addKeyValue("event.duration", (long) (elapsed * 1000000))
                .log(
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
