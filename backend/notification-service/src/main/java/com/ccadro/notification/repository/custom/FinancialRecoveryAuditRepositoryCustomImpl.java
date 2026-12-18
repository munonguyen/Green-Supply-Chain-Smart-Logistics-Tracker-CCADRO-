package com.ccadro.notification.repository.custom;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class FinancialRecoveryAuditRepositoryCustomImpl implements FinancialRecoveryAuditRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int insertFinancialDeadLetter(
            UUID randomUUID,
            String sourceService,
            String topic,
            int partition,
            long offset,
            Object traceId,
            String simpleName) {
        return jdbc.update(
                """
        INSERT INTO financial_dead_letter (id,
                       source_service, topic, partition_id, record_offset, trace_id, error_type)
        VALUES (?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY
        UPDATE id=financial_dead_letter.id
        """,
                randomUUID,
                sourceService,
                topic,
                partition,
                offset,
                traceId,
                simpleName);
    }
}
