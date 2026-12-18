package com.ccadro.payment.repository.custom;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.payment.repository.support.FinancialJournal;

import lombok.RequiredArgsConstructor;

import io.micrometer.core.instrument.*;

@Repository
@RequiredArgsConstructor
public class FinancialWorkflowRepositoryCustomImpl implements FinancialWorkflowRepositoryCustom {
    private final FinancialJournal journal;
    private final JdbcTemplate business;

    @Override
    public void insertFinancialOperationAttempt(
            UUID id, String service, String operation, String reference, String traceId, String spanId) {
        journal.update(
                "INSERT INTO"
                        + " financial_operation_attempt(id,service_name,operation,reference,trace_id,span_id)"
                        + " VALUES(?,?,?,?,?,?)",
                id,
                service,
                operation,
                reference,
                traceId,
                spanId);
    }

    @Override
    public void updateFinancialOperationAttempt(String reference, String from, String to, UUID id) {
        journal.update(
                "UPDATE financial_operation_attempt SET reference=?,from_state=?,to_state=? WHERE id=?",
                reference,
                from,
                to,
                id);
    }

    @Override
    public int insertFinancialTransition(
            UUID randomUUID,
            UUID attemptId,
            String reference,
            String operation,
            String from,
            String to,
            String traceId) {
        return business.update(
                """
        INSERT INTO financial_transition (id,
                       attempt_id, reference, OPERATION, from_state, to_state, trace_id)
        VALUES (?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY
        UPDATE id=financial_transition.id
        """,
                randomUUID,
                attemptId,
                reference,
                operation,
                from,
                to,
                traceId);
    }

    @Override
    public void updateFinancialOperationAttemptForReference(String reference, UUID id) {
        journal.update("UPDATE financial_operation_attempt SET reference=? WHERE id=?", reference, id);
    }

    @Override
    public void updateFinancialOperationAttemptForFinish(String outcome, double elapsed, Object simpleName, UUID id) {
        journal.update(
                "UPDATE financial_operation_attempt SET"
                        + " outcome=?,completed_at=now(),duration_ms=?,error_type=? WHERE id=?",
                outcome,
                elapsed,
                simpleName,
                id);
    }
}
