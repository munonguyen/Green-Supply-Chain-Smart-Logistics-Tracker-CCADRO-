package com.ccadro.payment.observability;

import java.time.Instant;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.payment.repository.custom.FinancialObservabilityQueryRepositoryCustom;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.micrometer.core.instrument.MeterRegistry;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FinancialObservabilityQueryService {
    private final FinancialObservabilityQueryRepositoryCustom queries;

    private final TelemetrySources sources;
    private final MeterRegistry meters;
    private final RuntimeProbes probes;
    private final KafkaOffsets offsets;

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> overview(int hours, ServiceActor caller) {
        if (hours < 1 || hours > 168) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var summary = queries.countFinancialTransition(hours);
        // Nearest-rank p95 over completed durations; NULL means there are no duration samples.
        summary.put("p95_ms", queries.countFinancialOperationAttempt(hours));
        summary.put("committedTransitions", queries.countFinancialTransitionForOverview(hours));
        var transitions = queries.countFinancialOperationAttemptForOverview(hours);
        var queues = queries.countOutboxEvent();
        var email = queries.countPaymentEmailInbox();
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
        return queries.attempts(input, outcome, hours);
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> health(ServiceActor caller) {
        return probes.snapshot();
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> kafka(ServiceActor caller) {
        return offsets.snapshot();
    }

    @Transactional(readOnly = true, propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> latency(ServiceActor caller) {
        return sources.latency();
    }

    @Transactional(readOnly = true, propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> trace(String traceId, ServiceActor caller) {
        if (!traceId.matches("[a-f0-9]{32}") || traceId.equals("0".repeat(32)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trace ID phải là 32 ký tự hex");
        var timeline = queries.findFinancialOperationAttempt(traceId);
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
