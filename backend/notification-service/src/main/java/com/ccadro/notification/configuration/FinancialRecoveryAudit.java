package com.ccadro.notification.configuration;

import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.ccadro.notification.repository.custom.FinancialRecoveryAuditRepositoryCustom;
import com.ccadro.observability.FinancialKafkaConfiguration;

import lombok.RequiredArgsConstructor;

import io.micrometer.tracing.Tracer;

@Component
@RequiredArgsConstructor
public class FinancialRecoveryAudit implements FinancialKafkaConfiguration.RecoveryAudit {
    private final FinancialRecoveryAuditRepositoryCustom queries;

    private final Tracer tracer;

    public void recovered(ConsumerRecord<?, ?> record, Exception failure) {
        var span = tracer.currentSpan();
        queries.insertFinancialDeadLetter(
                UUID.randomUUID(),
                "notification-service",
                record.topic(),
                record.partition(),
                record.offset(),
                span == null ? null : span.context().traceId(),
                failure.getClass().getSimpleName());
        LoggerFactory.getLogger("financial.kafka")
                .error(
                        "event=kafka.dlt.confirmed topic={} partition={} offset={} error_type={}",
                        record.topic(),
                        record.partition(),
                        record.offset(),
                        failure.getClass().getSimpleName());
    }
}
