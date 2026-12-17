package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentEvidenceRepositoryCustomImpl implements PaymentEvidenceRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findContractReview(String contractNumber) {
        return jdbc.queryForList(
                "SELECT signed_pdf FROM contract_review WHERE contract_number=? AND" + " status='APPROVED'",
                contractNumber);
    }

    @Override
    public int insertPaymentEvidence(
            UUID id,
            String transactionCode,
            String createdByUsername,
            String effectiveRecipient,
            String data,
            String hash,
            String html,
            String htmlHash,
            String state,
            String contractNumber,
            String contractPdfBase64,
            String contractPdfSha256,
            String receiptPdfBase64,
            String receiptPdfSha256,
            String legalName,
            String taxCode,
            String businessLicense,
            String representativeName,
            String address,
            String kafkaTopic) {
        return jdbc.update(
                """
INSERT INTO payment_evidence (id,
               transaction_code, owner_username, recipient_email, snapshot_json, snapshot_sha256, html_content,
               html_sha256, delivery_status, contract_number, contract_pdf_base64, contract_pdf_sha256, receipt_pdf_base64,
               receipt_pdf_sha256, buyer_legal_name, buyer_tax_code, buyer_business_license, buyer_representative, buyer_address,
               kafka_topic)
VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY
UPDATE id=payment_evidence.id
""",
                id,
                transactionCode,
                createdByUsername,
                effectiveRecipient,
                data,
                hash,
                html,
                htmlHash,
                state,
                contractNumber,
                contractPdfBase64,
                contractPdfSha256,
                receiptPdfBase64,
                receiptPdfSha256,
                legalName,
                taxCode,
                businessLicense,
                representativeName,
                address,
                kafkaTopic);
    }

    @Override
    public List<Map<String, Object>> findPaymentEvidence(String transactionCode) {
        return jdbc.queryForList("SELECT * FROM payment_evidence WHERE transaction_code=?", transactionCode);
    }

    @Override
    public int updatePaymentEvidence(Object id) {
        return jdbc.update(
                "UPDATE payment_evidence SET delivery_status='PENDING',attempts=0,next_attempt_at=NOW()"
                        + " WHERE id=?",
                id);
    }

    @Override
    public int updateOutboxEvent(String aggregateType, Object aggregateId) {
        return jdbc.update(
                "UPDATE outbox_event SET"
                        + " status='PENDING',retry_count=0,next_attempt_at=CURRENT_TIMESTAMP(6),claim_token=NULL,claimed_at=NULL"
                        + " WHERE aggregate_type=? AND aggregate_id=?",
                aggregateType,
                aggregateId);
    }
}
