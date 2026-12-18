package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ContractReviewRepositoryCustomImpl implements ContractReviewRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public boolean hasPortalReceipt(String number, String actor, String documentSha256) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM contract_portal_receipts WHERE contract_number=? AND recipient_username=? AND document_sha256=?)",
                Boolean.class,
                number,
                actor,
                documentSha256));
    }

    @Override
    public int insertPortalReceipt(String number, String actor, String documentSha256) {
        return jdbc.update(
                "INSERT INTO contract_portal_receipts(contract_number,recipient_username,document_sha256) VALUES(?,?,?) ON DUPLICATE KEY UPDATE received_at=received_at",
                number,
                actor,
                documentSha256);
    }

    @Override
    public List<Map<String, Object>> findCompanies(String customerId) {
        return jdbc.queryForList(
                "SELECT company_email,company_name,tax_code,headquarters_address,representative_name"
                        + " FROM companies WHERE company_code=? AND is_deleted=false AND"
                        + " kyc_status='VERIFIED'",
                customerId);
    }

    @Override
    public int insertContractReview(
            String number, String actor, String email, String snapshot, String documentSha256, byte[] issuedPdf) {
        return jdbc.update(
                """
            INSERT INTO contract_review (contract_number,
                           invited_by, recipient_email, document_snapshot, document_sha256, issued_pdf)
            VALUES (?, ?, ?, ?, ?, ?) ON DUPLICATE KEY
            UPDATE contract_number=contract_review.contract_number
            """,
                number,
                actor,
                email,
                snapshot,
                documentSha256,
                issuedPdf);
    }

    @Override
    public int insertContractMailOutbox(UUID id, String number, Object recipientEmail, Object documentSnapshot) {
        return jdbc.update(
                "INSERT INTO contract_mail_outbox (id, contract_number, recipient_email, document_snapshot) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE id=contract_mail_outbox.id",
                id,
                number,
                recipientEmail,
                documentSnapshot);
    }

    @Override
    public int updateContractMailOutbox(String parent, String number) {
        return jdbc.update(
                "UPDATE contract_mail_outbox SET traceparent=coalesce(traceparent,?) WHERE contract_number=?",
                parent,
                number);
    }

    @Override
    public List<Map<String, Object>> findContractReview(String number) {
        return jdbc.queryForList(
                """
            SELECT r.contract_number,r.status,r.document_sha256,r.representative_name,r.authority_reference,r.submitted_at,r.reviewed_at,
                   r.reviewed_by,r.review_evidence,r.rejection_reason,COALESCE(i.status,
                                                                        m.status, 'PENDING') AS email_status,
                   r.document_text_check,r.digital_signature_present,r.verification_method,
                   co.representative_name AS approved_representative_name
            FROM contract_review r
            JOIN b2b_contracts c ON c.contract_number=r.contract_number
            LEFT JOIN companies co ON co.company_code=c.customer_id
            LEFT JOIN contract_mail_outbox m ON m.contract_number=r.contract_number
            LEFT JOIN contract_mail_inbox i ON i.id=m.id
            WHERE r.contract_number=?
            """,
                number);
    }

    @Override
    public List<Map<String, Object>> findContractReviewForDocument(String number) {
        return jdbc.queryForList("SELECT issued_pdf FROM contract_review WHERE contract_number=?", number);
    }

    @Override
    public Integer countContractMailOutbox(String number) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM contract_mail_outbox m JOIN contract_mail_inbox i ON i.id=m.id "
                        + "WHERE m.contract_number=? AND i.status='SENT'",
                Integer.class,
                number);
    }

    @Override
    public List<Map<String, Object>> findCompanyRepresentatives(String customerId) {
        return jdbc.queryForList(
                "SELECT representative_name FROM companies WHERE company_code=? AND"
                        + " kyc_status='VERIFIED' AND is_deleted=false",
                customerId);
    }

    @Override
    public int updateContractReview(
            String actor,
            String representativeName,
            String authorityReference,
            byte[] signed,
            String signedPdfSha256,
            String textCheck,
            boolean digitalSignature,
            String documentSha256,
            String number) {
        return jdbc.update(
                """
            UPDATE contract_review
            SET status='PENDING_REVIEW',submitted_by=?,representative_name=?,authority_reference=?,signed_pdf=?,signed_pdf_sha256=?,
                document_text_check=?,digital_signature_present=?,submitted_document_sha256=?,submitted_at=now(),reviewed_by=NULL,
                reviewed_at=NULL,review_evidence=NULL,rejection_reason=NULL,verification_method=NULL
            WHERE contract_number=?
            """,
                actor,
                representativeName,
                authorityReference,
                signed,
                signedPdfSha256,
                textCheck,
                digitalSignature,
                documentSha256,
                number);
    }

    @Override
    public int updateContractReviewForReview(
            Object status,
            String actor,
            String evidenceReference,
            Object reason,
            Object verificationMethod,
            String number) {
        return jdbc.update(
                "UPDATE contract_review SET"
                        + " status=?,reviewed_by=?,reviewed_at=now(),review_evidence=?,rejection_reason=?,verification_method=?"
                        + " WHERE contract_number=?",
                status,
                actor,
                evidenceReference,
                reason,
                verificationMethod,
                number);
    }

    @Override
    public List<Map<String, Object>> findContractReviewForAttachment(String number) {
        return jdbc.queryForList(
                "SELECT signed_pdf,authority_pdf FROM contract_review WHERE contract_number=?", number);
    }

    @Override
    public Integer countB2bContracts(String shipment, String customer) {
        return jdbc.queryForObject(
                """
            SELECT COUNT(*)
            FROM b2b_contracts AS c
            JOIN contract_review AS r ON r.contract_number = c.contract_number
            JOIN companies AS co ON co.company_code = c.customer_id
            WHERE co.kyc_status = 'VERIFIED'
              AND co.is_deleted = FALSE
              AND c.shipment_code = ?
              AND c.customer_id = ?
              AND c.is_deleted = FALSE
              AND c.contract_status IN ('SIGNED_ACTIVE', 'SETTLED')
              AND r.status = 'APPROVED'
              AND CAST(JSON_UNQUOTE(JSON_EXTRACT(CAST(r.document_snapshot AS JSON), '$.contractValueVnd')) AS SIGNED) = c.contract_value_vnd
            """,
                Integer.class,
                shipment,
                customer);
    }

    @Override
    public int insertContractReviewHistory(UUID eventId, String event, String actor, String number) {
        return jdbc.update(
                """
            INSERT INTO contract_review_history(id,
                          contract_number, event_type, actor, metadata, signed_pdf, authority_pdf)
            SELECT ?,contract_number,?,?,
                   JSON_OBJECT('contract_number',
                     r.`contract_number`, 'status', r.`status`, 'invited_by', r.`invited_by`, 'recipient_email',
                     r.`recipient_email`, 'document_snapshot', r.`document_snapshot`, 'document_sha256', r.`document_sha256`, 'submitted_by',
                     r.`submitted_by`, 'representative_name', r.`representative_name`, 'authority_reference', r.`authority_reference`,
                     'signed_pdf_sha256', r.`signed_pdf_sha256`, 'submitted_at', r.`submitted_at`, 'reviewed_by', r.`reviewed_by`, 'reviewed_at',
                     r.`reviewed_at`, 'review_evidence', r.`review_evidence`, 'rejection_reason', r.`rejection_reason`, 'document_text_check',
                     r.`document_text_check`, 'digital_signature_present', r.`digital_signature_present`, 'submitted_document_sha256',
                     r.`submitted_document_sha256`, 'verification_method', r.`verification_method`),signed_pdf,authority_pdf
            FROM contract_review r
            WHERE contract_number=?
            """,
                eventId,
                event,
                actor,
                number);
    }

    @Override
    public int insertBusinessEmailOutbox(UUID eventId, String payload, String number) {
        return jdbc.update(
                """
            INSERT INTO business_email_outbox (id,
                           event_type, aggregate_reference, recipient_email, payload_json)
            SELECT ?, ?, r.contract_number, r.recipient_email,
                   JSON_OBJECT('contractType', c.contract_type, 'reason', r.rejection_reason)
            FROM contract_review AS r
            JOIN b2b_contracts AS c ON c.contract_number = r.contract_number
            WHERE r.contract_number = ? ON DUPLICATE KEY
              UPDATE id=business_email_outbox.id
            """,
                eventId,
                payload,
                number);
    }

    @Override
    public int updateBusinessEmailOutbox(String parent, UUID eventId) {
        return jdbc.update("UPDATE business_email_outbox SET traceparent=? WHERE id=?", parent, eventId);
    }

    @Override
    public List<Map<String, Object>> lockContractReview(String n) {
        return jdbc.queryForList("SELECT * FROM contract_review WHERE contract_number=? FOR UPDATE", n);
    }
}
