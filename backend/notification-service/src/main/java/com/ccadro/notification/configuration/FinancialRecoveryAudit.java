package com.ccadro.notification.configuration;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.ccadro.observability.FinancialKafkaConfiguration;

import io.micrometer.tracing.Tracer;

@Component
@lombok.RequiredArgsConstructor
public class FinancialRecoveryAudit implements FinancialKafkaConfiguration.RecoveryAudit {
    private final JdbcTemplate jdbc;
    private final Tracer tracer;

    public void recovered(org.apache.kafka.clients.consumer.ConsumerRecord<?, ?> record, Exception failure) {
        var span = tracer.currentSpan();
        jdbc.update(
                """
        INSERT INTO financial_dead_letter (id,
                       source_service, topic, partition_id, record_offset, trace_id, error_type)
        VALUES (?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY
        UPDATE id=financial_dead_letter.id
        """,
                UUID.randomUUID(),
                "notification-service",
                record.topic(),
                record.partition(),
                record.offset(),
                span == null ? null : span.context().traceId(),
                failure.getClass().getSimpleName());
        org.slf4j.LoggerFactory.getLogger("financial.kafka")
                .error(
                        "event=kafka.dlt.confirmed topic={} partition={} offset={} error_type={}",
                        record.topic(),
                        record.partition(),
                        record.offset(),
                        failure.getClass().getSimpleName());
    }
}
