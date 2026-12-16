package com.ccadro.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.repository.B2bContractRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ContractReviewService {
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ccadro.observability.TraceCarrier traces;

    private final JdbcTemplate jdbc;
    private final B2bContractRepository contracts;
    private final FinancialActorAccess access;
    private final ObjectMapper json;

    @Transactional
    public Map<String, Object> invite(String number, String actor, String scope) {
        access.requireAdmin(scope);
        B2bContract c = contract(number);
        requirePartnership(c);
        require(
                Set.of("DRAFT", "SIGNED_ACTIVE").contains(c.getContractStatus()),
                "Chỉ phát hành hợp đồng còn hiệu lực xử lý");
        var company = jdbc.queryForList(
                "SELECT company_email,company_name,tax_code,headquarters_address,representative_name"
                        + " FROM companies WHERE company_code=? AND is_deleted=false AND"
                        + " kyc_status='VERIFIED'",
                c.getCustomerId());
        require(
                company.size() == 1 && company.get(0).get("company_email") != null,
                "Cần xác minh doanh nghiệp và email liên hệ trước khi phát hành");
        String email = company.get(0).get("company_email").toString();
        require(!email.isBlank(), "Email doanh nghiệp chưa có");
        String snapshot;
        try {
            snapshot = json.writeValueAsString(c);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot snapshot contract", e);
        }
        byte[] issuedPdf = ContractIssueDocument.render(c, company.get(0));
        jdbc.update(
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
                sha256(issuedPdf),
                issuedPdf);
        var review = lock(number);
        require("INVITED".equals(review.get("status")), "Hợp đồng đã được nộp hoặc thẩm định");
        // Only one invitation event per immutable issued contract.
        jdbc.update(
                "INSERT INTO contract_mail_outbox (id, contract_number, recipient_email, document_snapshot) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE id=contract_mail_outbox.id",
                UUID.nameUUIDFromBytes(("contract-invite:" + number).getBytes(StandardCharsets.UTF_8)),
                number,
                review.get("recipient_email"),
                review.get("document_snapshot"));
        if (traces != null)
            jdbc.update(
                    "UPDATE contract_mail_outbox SET traceparent=coalesce(traceparent,?) WHERE contract_number=?",
                    traces.parent(),
                    number);
        return view(number, actor, scope);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> view(String number, String actor, String scope) {
        var c = contract(number);
        access.requireCustomer(c.getCustomerId(), actor, scope);
        var rows = jdbc.queryForList(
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
        if (rows.isEmpty()) return Map.of("status", "NOT_ISSUED");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public String document(String number, String actor, String scope) {
        var c = contract(number);
        access.requireCustomer(c.getCustomerId(), actor, scope);
        var rows = jdbc.queryForList("SELECT issued_pdf FROM contract_review WHERE contract_number=?", number);
        require(!rows.isEmpty(), "Hợp đồng chưa phát hành");
        return Base64.getEncoder().encodeToString((byte[]) rows.get(0).get("issued_pdf"));
    }

    @Transactional
    public Map<String, Object> submit(String number, Submission s, String actor, String scope) {
        var c = contract(number);
        access.requireCustomer(c.getCustomerId(), actor, scope);
        require(Set.of("DRAFT", "SIGNED_ACTIVE").contains(c.getContractStatus()), "Hợp đồng không còn nhận hồ sơ");
        var r = lock(number);
        require(
                Set.of("INVITED", "REJECTED").contains(r.get("status")),
                "Đã nhận bản hợp đồng có chữ ký, đang chờ xác nhận");
        require(Objects.equals(r.get("document_sha256"), s.documentSha256()), "Phiên bản hợp đồng đã thay đổi");
        Integer sent = jdbc.queryForObject(
                "SELECT count(*) FROM contract_mail_outbox m JOIN contract_mail_inbox i ON i.id=m.id "
                        + "WHERE m.contract_number=? AND i.status='SENT'",
                Integer.class,
                number);
        require(sent != null && sent > 0, "Email hợp đồng chưa được nhà cung cấp xác nhận gửi");
        requirePartnership(c);
        var company = jdbc.queryForList(
                "SELECT representative_name FROM companies WHERE company_code=? AND"
                        + " kyc_status='VERIFIED' AND is_deleted=false",
                c.getCustomerId());
        require(
                company.size() == 1 && company.get(0).get("representative_name") != null,
                "Chưa có người đại diện doanh nghiệp đã duyệt");
        String representative =
                company.get(0).get("representative_name").toString().trim();
        require(
                representative.equalsIgnoreCase(s.representativeName().trim()),
                "Người ký phải khớp người đại diện đã duyệt. Cập nhật hồ sơ doanh nghiệp nếu có thay đổi ủy"
                        + " quyền.");
        byte[] signed = pdf(s.signedPdfBase64());
        String textCheck = ContractReturnChecks.textCheck((byte[]) r.get("issued_pdf"), signed);
        boolean digitalSignature = ContractReturnChecks.hasSignature(signed);
        jdbc.update(
                """
            UPDATE contract_review
            SET status='PENDING_REVIEW',submitted_by=?,representative_name=?,authority_reference=?,signed_pdf=?,signed_pdf_sha256=?,
                document_text_check=?,digital_signature_present=?,submitted_document_sha256=?,submitted_at=now(),reviewed_by=NULL,
                reviewed_at=NULL,review_evidence=NULL,rejection_reason=NULL,verification_method=NULL
            WHERE contract_number=?
            """,
                actor,
                s.representativeName(),
                "Người đại diện theo hồ sơ doanh nghiệp đã duyệt",
                signed,
                sha256(signed),
                textCheck,
                digitalSignature,
                s.documentSha256(),
                number);
        audit(number, "SIGNED_COPY_RECEIVED", actor);
        return view(number, actor, scope);
    }

    @Transactional
    public Map<String, Object> review(String number, Decision d, String actor, String scope) {
        access.requireAdmin(scope);
        var c = contract(number);
        requirePartnership(c);
        var r = lock(number);
        require("PENDING_REVIEW".equals(r.get("status")), "Hồ sơ không ở trạng thái chờ thẩm định");
        require(
                !Objects.equals(actor, r.get("submitted_by")) && !Objects.equals(actor, r.get("invited_by")),
                "Người thẩm định phải độc lập với người phát hành và người nộp");
        if (d.approve()) {
            var representatives = jdbc.queryForList(
                    "SELECT representative_name FROM companies WHERE company_code=? AND"
                            + " kyc_status='VERIFIED' AND is_deleted=false",
                    c.getCustomerId());
            require(
                    representatives.size() == 1
                            && representatives.get(0).get("representative_name") != null
                            && representatives
                                    .get(0)
                                    .get("representative_name")
                                    .toString()
                                    .trim()
                                    .equalsIgnoreCase(Objects.toString(r.get("representative_name"), "")
                                            .trim()),
                    "Người ký gửi lại không khớp người đại diện đang được duyệt");
            try {
                require(
                        json.readTree(r.get("document_snapshot").toString())
                                .equals(json.readTree(json.writeValueAsString(c))),
                        "Nội dung hợp đồng đã thay đổi sau phát hành, cần phát hành lại phiên bản mới");
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
            require(
                    d.signerAuthorityChecked() && d.signatureValidated() && d.documentMatched(),
                    "Cần đối chiếu người ký với hồ sơ đã duyệt, chữ ký và nội dung hợp đồng gửi lại");
            require(
                    d.evidenceReference() != null && !d.evidenceReference().isBlank(),
                    "Cần lưu tham chiếu biên bản xác minh độc lập");
            require(
                    Set.of("DRAFT", "SIGNED_ACTIVE").contains(c.getContractStatus()),
                    "Hợp đồng không còn ở trạng thái được thẩm định");
            c.setContractStatus("SIGNED_ACTIVE");
            c.setSignedByCustomerUser(r.get("submitted_by").toString());
            c.setCustomerSignatureHash("SHA256:" + r.get("signed_pdf_sha256"));
            c.setSignedAt(java.time.Instant.now());
            contracts.save(c);
        } else require(d.reason() != null && !d.reason().isBlank(), "Cần ghi rõ lý do từ chối");
        jdbc.update(
                "UPDATE contract_review SET"
                        + " status=?,reviewed_by=?,reviewed_at=now(),review_evidence=?,rejection_reason=?,verification_method=?"
                        + " WHERE contract_number=?",
                d.approve() ? "APPROVED" : "REJECTED",
                actor,
                d.evidenceReference(),
                d.approve() ? null : d.reason(),
                d.approve() ? "MANUAL_INDEPENDENT_REVIEW" : null,
                number);
        audit(number, d.approve() ? "APPROVED" : "REJECTED", actor);
        return view(number, actor, scope);
    }

    @Transactional(readOnly = true)
    public byte[] attachment(String number, boolean authority, String actor, String scope) {
        access.requireAdmin(scope);
        var rows = jdbc.queryForList(
                "SELECT signed_pdf,authority_pdf FROM contract_review WHERE contract_number=?", number);
        require(!rows.isEmpty(), "Hồ sơ chưa nộp");
        byte[] bytes = (byte[]) rows.get(0).get(authority ? "authority_pdf" : "signed_pdf");
        require(bytes != null, "Chưa có tài liệu");
        return bytes;
    }

    public void requireApproved(String shipment, String customer) {
        Integer count = jdbc.queryForObject(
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
        require(count != null && count > 0, "Hợp đồng gửi lại phải được xác nhận trước khi thanh toán");
        requireActivePartnership(customer);
    }

    private void requirePartnership(B2bContract contract) {
        if (!"MASTER_MSA".equals(contract.getContractType())) requireActivePartnership(contract.getCustomerId());
    }

    private void requireActivePartnership(String customer) {
        var partner = contracts.findTopByCustomerIdAndContractTypeAndContractStatusOrderByCreatedAtDesc(
                customer, "MASTER_MSA", "SIGNED_ACTIVE");
        require(
                partner.isPresent()
                        && (partner.get().getEffectiveTo() == null
                                || partner.get().getEffectiveTo().isAfter(java.time.Instant.now()))
                        && (partner.get().getEffectiveFrom() == null
                                || !partner.get().getEffectiveFrom().isAfter(java.time.Instant.now())),
                "Doanh nghiệp cần có hợp đồng hợp tác chính thức còn hiệu lực trước khi làm việc từng" + " chuyến");
    }

    private void audit(String number, String event, String actor) {
        UUID eventId = UUID.randomUUID();
        jdbc.update(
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

        jdbc.update(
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
                "CONTRACT_" + event,
                number);
        if (traces != null)
            jdbc.update("UPDATE business_email_outbox SET traceparent=? WHERE id=?", traces.parent(), eventId);
    }

    private Map<String, Object> lock(String n) {
        var rows = jdbc.queryForList("SELECT * FROM contract_review WHERE contract_number=? FOR UPDATE", n);
        require(!rows.isEmpty(), "Hợp đồng chưa được phát hành qua email");
        return rows.get(0);
    }

    private B2bContract contract(String n) {
        var c = contracts.findByContractNumber(n).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        require(!Boolean.TRUE.equals(c.getIsDeleted()), "Hợp đồng đã xóa");
        return c;
    }

    private byte[] pdf(String value) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(value);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tệp PDF không hợp lệ");
        }
        require(
                bytes.length > 5
                        && bytes.length <= 2_000_000
                        && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                "Chỉ nhận PDF tối đa 2 MB");
        try (var document = org.apache.pdfbox.pdmodel.PDDocument.load(bytes)) {
            require(!document.isEncrypted() && document.getNumberOfPages() > 0, "PDF không được mã hóa");
            for (var object : document.getDocument().getObjects()) {
                if (object.getObject() instanceof org.apache.pdfbox.cos.COSDictionary dictionary) {
                    require(
                            !dictionary.containsKey(org.apache.pdfbox.cos.COSName.JS)
                                    && !dictionary.containsKey(org.apache.pdfbox.cos.COSName.JAVA_SCRIPT)
                                    && !dictionary.containsKey(org.apache.pdfbox.cos.COSName.OPEN_ACTION)
                                    && !dictionary.containsKey(org.apache.pdfbox.cos.COSName.EMBEDDED_FILES),
                            "PDF chứa hành động hoặc tệp nhúng, cần nộp tài liệu an toàn");
                }
            }
        } catch (java.io.IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không đọc được PDF");
        }
        return bytes;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public record Submission(
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 200)
                    String representativeName,
            @jakarta.validation.constraints.Size(max = 500) String authorityReference,
            @jakarta.validation.constraints.Pattern(regexp = "[a-f0-9]{64}") @jakarta.validation.constraints.NotNull
                    String documentSha256,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 2_666_668)
                    String signedPdfBase64,
            @jakarta.validation.constraints.Size(max = 2_666_668) String authorityPdfBase64) {}

    public record Decision(
            boolean approve,
            boolean companyRegistryChecked,
            boolean signerAuthorityChecked,
            boolean signatureValidated,
            boolean documentMatched,
            @jakarta.validation.constraints.Size(max = 2000) String evidenceReference,
            @jakarta.validation.constraints.Size(max = 2000) String reason) {}
}
