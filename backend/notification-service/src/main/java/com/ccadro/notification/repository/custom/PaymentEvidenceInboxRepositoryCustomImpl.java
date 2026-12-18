package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentEvidenceInboxRepositoryCustomImpl implements PaymentEvidenceInboxRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int insertPaymentEmailInbox(
            UUID id,
            String recipientEmail,
            String subject,
            String snapshotJson,
            String snapshotSha256,
            String htmlContent,
            String htmlSha256,
            String contractNumber,
            String transactionCode,
            String contractPdfBase64,
            String contractPdfSha256,
            String receiptPdfBase64,
            String receiptPdfSha256) {
        return jdbc.update(
                """
INSERT INTO payment_email_inbox (event_id,
               recipient_email, subject, snapshot_json, snapshot_sha256, html_content, html_sha256, contract_number,
               transaction_code, contract_pdf_base64, contract_pdf_sha256, receipt_pdf_base64, receipt_pdf_sha256)
VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY
UPDATE event_id=payment_email_inbox.event_id
""",
                id,
                recipientEmail,
                subject,
                snapshotJson,
                snapshotSha256,
                htmlContent,
                htmlSha256,
                contractNumber,
                transactionCode,
                contractPdfBase64,
                contractPdfSha256,
                receiptPdfBase64,
                receiptPdfSha256);
    }

    @Override
    public int updatePaymentEmailInbox(String parent, UUID id) {
        return jdbc.update(
                "UPDATE payment_email_inbox SET traceparent=coalesce(traceparent,?) WHERE event_id=?", parent, id);
    }

    @Override
    public Map<String, Object> findPaymentEmailInbox(UUID id) {
        return jdbc.queryForMap("SELECT * FROM payment_email_inbox WHERE event_id=?", id);
    }

    @Override
    public List<Map<String, Object>> findPaymentEmailInboxForStatus(UUID id) {
        return jdbc.queryForList(
                "SELECT event_id,status,attempts,provider_message_id,accepted_at,last_error FROM"
                        + " payment_email_inbox WHERE event_id=?",
                id);
    }

    @Override
    public int updatePaymentEmailInboxForRetry(UUID id) {
        return jdbc.update(
                "UPDATE payment_email_inbox SET"
                        + " status='PENDING',attempts=0,next_attempt_at=NOW(),last_error=NULL,callback_claim_token=NULL,callback_claimed_at=NULL,callback_next_attempt_at=CURRENT_TIMESTAMP(6)"
                        + " WHERE event_id=? AND status='FAILED'",
                id);
    }
}
