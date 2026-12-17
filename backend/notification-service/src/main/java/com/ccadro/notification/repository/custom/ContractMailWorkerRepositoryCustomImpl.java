package com.ccadro.notification.repository.custom;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ContractMailWorkerRepositoryCustomImpl implements ContractMailWorkerRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int insertContractMailInbox(UUID id, String payload) {
        return jdbc.update(
                "INSERT INTO contract_mail_inbox (id, payload_json) VALUES (?, CAST(? AS JSON)) ON DUPLICATE KEY UPDATE id=contract_mail_inbox.id",
                id,
                payload);
    }

    @Override
    public int updateContractMailInbox(String parent, UUID id) {
        return jdbc.update("UPDATE contract_mail_inbox SET traceparent=coalesce(traceparent,?) WHERE id=?", parent, id);
    }

    @Override
    public int updateContractMailInboxForDeliver(int attempts, Object status, int retrySeconds, Object id) {
        return jdbc.update(
                "UPDATE contract_mail_inbox SET attempts = ?, status = ?, next_attempt_at = CURRENT_TIMESTAMP() + INTERVAL ? SECOND WHERE id = ? AND status = 'PROCESSING'",
                attempts,
                status,
                retrySeconds,
                id);
    }

    @Override
    public int recordDeliveryOutcome(Object status, String messageId, boolean accepted, Object id) {
        return jdbc.update(
                "UPDATE contract_mail_inbox SET status=?,provider_message_id=?,sent_at=CASE WHEN ? THEN"
                        + " now() ELSE NULL END WHERE id=? AND status='PROCESSING'",
                status,
                messageId,
                accepted,
                id);
    }
}
