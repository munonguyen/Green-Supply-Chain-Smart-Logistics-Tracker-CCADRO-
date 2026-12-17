package com.ccadro.notification.repository.custom;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.notification.repository.projection.EmailInbox;
import com.ccadro.pagination.JdbcPages;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class BusinessEmailRepositoryCustomImpl implements BusinessEmailRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public PageResult<Map<String, Object>> page(PageInput input, String status, String kind) {
        String sql = JOBS + " WHERE 1=1";
        Map<String, Object> values = new HashMap<>();
        if (status != null && !status.isBlank()) {
            sql += " AND status=:status";
            values.put("status", status);
        }
        if (kind != null && !kind.isBlank()) {
            sql += " AND kind=:kind";
            values.put("kind", kind);
        }
        if (input.getQ() != null && !input.getQ().isBlank()) {
            sql += " AND UNACCENT_IMMUTABLE(LOWER(CONCAT(COALESCE(aggregate_reference, ''), ' ',"
                    + " recipient_email))) LIKE :search ESCAPE '!'";
            values.put(
                    "search",
                    "%" + JpaPages.escape(JpaPages.normalize(input.getQ().strip())) + "%");
        }
        return JdbcPages.query(jdbc, sql, "created_at DESC,id DESC", values, input);
    }

    @Override
    public int insertBusinessEmailInbox(
            UUID id, String eventType, String aggregateReference, String recipientEmail, String payload) {
        return jdbc.update(
                """
        INSERT INTO business_email_inbox (id,
                       event_type, aggregate_reference, recipient_email, payload_json)
        VALUES (?, ?, ?, ?, CAST(? AS JSON)) ON DUPLICATE KEY
        UPDATE id=business_email_inbox.id
        """,
                id,
                eventType,
                aggregateReference,
                recipientEmail,
                payload);
    }

    @Override
    public int updateBusinessEmailInbox(int processingTimeout) {
        return jdbc.update(
                """
UPDATE business_email_inbox
SET status = 'REVIEW_REQUIRED', last_error = 'Interrupted delivery; check provider before retry'
WHERE status = 'PROCESSING'
  AND processing_started_at < CURRENT_TIMESTAMP() - INTERVAL ? SECOND
""",
                processingTimeout);
    }

    @Override
    public List<Map<String, Object>> lockBusinessEmailInbox() {
        return jdbc.queryForList("SELECT * FROM business_email_inbox WHERE status='PENDING' AND"
                + " next_attempt_at<=now() ORDER BY created_at LIMIT 5 FOR UPDATE"
                + " SKIP LOCKED");
    }

    @Override
    public int updateBusinessEmailInboxForDeliver(Object id) {
        return jdbc.update(
                "UPDATE business_email_inbox SET"
                        + " status='PROCESSING',processing_started_at=now(),attempts=attempts+1"
                        + " WHERE id=?",
                id);
    }

    @Override
    public int scheduleDeliveryRetry(Object status, int retrySeconds, Object id) {
        return jdbc.update(
                "UPDATE business_email_inbox SET status = ?, last_error = 'Email delivery failed',"
                        + " next_attempt_at = CURRENT_TIMESTAMP() + INTERVAL ? SECOND WHERE id = ? AND"
                        + " status = 'PROCESSING'",
                status,
                retrySeconds,
                id);
    }

    @Override
    public int recordProviderAcceptance(String messageId, Object id) {
        return jdbc.update(
                "UPDATE business_email_inbox SET"
                        + " status='SENT',provider_message_id=?,sent_at=now(),last_error=NULL WHERE id=?"
                        + " AND status='PROCESSING'",
                messageId,
                id);
    }

    @Override
    public int recordUncertainDelivery(Object id) {
        return jdbc.update(
                "UPDATE business_email_inbox SET status='REVIEW_REQUIRED',last_error='Provider"
                        + " acknowledgement requires review' WHERE id=? AND status='PROCESSING'",
                id);
    }

    @Override
    public List<Map<String, Object>> findRecentJobs() {
        return jdbc.queryForList(JOBS + " ORDER BY created_at DESC,id DESC LIMIT 100");
    }

    @Override
    public List<Map<String, Object>> findBusinessEmailOutbox() {
        return jdbc.queryForList("SELECT id,event_type,aggregate_reference,status,attempts,last_error,created_at FROM"
                + " business_email_outbox WHERE status<>'PUBLISHED' ORDER BY created_at DESC LIMIT"
                + " 100");
    }

    @Override
    public Long countBusinessEmailOutbox() {
        return jdbc.queryForObject("SELECT count(*) FROM business_email_outbox WHERE status<>'PUBLISHED'", Long.class);
    }

    @Override
    public List<Map<String, Object>> lockBusinessEmailInboxForRetry(UUID id) {
        return jdbc.queryForList("SELECT status FROM business_email_inbox WHERE id=? FOR UPDATE", id);
    }

    @Override
    public int insertRelayRetryAudit(String id, String eventId, String queueName, String actor, String reason) {
        return jdbc.update(
                "INSERT INTO relay_retry_audit(id,event_id,queue_name,actor,reason)" + " VALUES(?,?,?,?,?)",
                id,
                eventId,
                queueName,
                actor,
                reason);
    }

    @Override
    public int insertBusinessEmailRetryAudit(UUID randomUUID, UUID id, String actor, String evidenceReference) {
        return jdbc.update(
                "INSERT INTO business_email_retry_audit(id,email_id,actor,evidence_reference) VALUES" + " (?,?,?,?)",
                randomUUID,
                id,
                actor,
                evidenceReference);
    }

    @Override
    public int updateBusinessEmailInboxForRetry(UUID id) {
        return jdbc.update(
                "UPDATE business_email_inbox SET"
                        + " status='PENDING',attempts=0,next_attempt_at=now(),processing_started_at=NULL,last_error=NULL"
                        + " WHERE id=?",
                id);
    }

    @Override
    public List<Map<String, Object>> lockDocumentDelivery(UUID id, EmailInbox inbox) {
        return jdbc.queryForList("SELECT status FROM " + inbox.table + " WHERE " + inbox.key + "=? FOR UPDATE", id);
    }

    @Override
    public int insertDocumentEmailRetryAudit(
            UUID randomUUID, String kind, UUID id, String actor, String evidenceReference) {
        return jdbc.update(
                "INSERT INTO document_email_retry_audit(id,email_kind,email_id,actor,evidence_reference)"
                        + " VALUES (?,?,?,?,?)",
                randomUUID,
                kind,
                id,
                actor,
                evidenceReference);
    }

    @Override
    public int resetDocumentDelivery(UUID id, EmailInbox inbox) {
        return jdbc.update(
                "UPDATE "
                        + inbox.table
                        + " SET status='PENDING',attempts=0,next_attempt_at=now(),processing_started_at=NULL,last_error=NULL"
                        + (inbox == EmailInbox.PAYMENT
                                ? ",status_callback_pending=false,callback_claim_token=NULL,callback_claimed_at=NULL,callback_next_attempt_at=CURRENT_TIMESTAMP(6)"
                                : "")
                        + " WHERE "
                        + inbox.key
                        + "=?",
                id);
    }

    private static final String JOBS =
            """
SELECT * FROM (
  SELECT id,'BUSINESS' AS kind,event_type,aggregate_reference,recipient_email,status,attempts,provider_message_id,last_error,created_at,sent_at FROM business_email_inbox
  UNION ALL
  SELECT i.id,'CONTRACT','CONTRACT_INVITATION',m.contract_number,m.recipient_email,i.status,i.attempts,i.provider_message_id,i.last_error,i.created_at,i.sent_at
    FROM contract_mail_inbox i JOIN contract_mail_outbox m USING(id)
  UNION ALL
  SELECT event_id,'PAYMENT','PAYMENT_RECEIPT',transaction_code,recipient_email,status,attempts,provider_message_id,last_error,created_at,accepted_at FROM payment_email_inbox
) jobs
""";
}
