package com.ccadro.payment.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.observability.TraceCarrier;
import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.repository.B2bContractRepository;
import com.ccadro.payment.repository.custom.ContractReviewRepositoryCustom;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ContractReviewService {
    private final ContractReviewRepositoryCustom queries;

    @Autowired(required = false)
    private TraceCarrier traces;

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
        var company = queries.findCompanies(c.getCustomerId());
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
        queries.insertContractReview(number, actor, email, snapshot, sha256(issuedPdf), issuedPdf);
        var review = lock(number);
        require("INVITED".equals(review.get("status")), "Hợp đồng đã được nộp hoặc thẩm định");
        // Only one invitation event per immutable issued contract.
        queries.insertContractMailOutbox(
                UUID.nameUUIDFromBytes(("contract-invite:" + number).getBytes(StandardCharsets.UTF_8)),
                number,
                review.get("recipient_email"),
                review.get("document_snapshot"));
        if (traces != null) queries.updateContractMailOutbox(traces.parent(), number);
        return view(number, actor, scope);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> view(String number, String actor, String scope) {
        var c = contract(number);
        access.requireCustomer(c.getCustomerId(), actor, scope);
        var rows = queries.findContractReview(number);
        if (rows.isEmpty()) return Map.of("status", "NOT_ISSUED");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public String document(String number, String actor, String scope) {
        var c = contract(number);
        access.requireCustomer(c.getCustomerId(), actor, scope);
        var rows = queries.findContractReviewForDocument(number);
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
        Integer sent = queries.countContractMailOutbox(number);
        require(sent != null && sent > 0, "Email hợp đồng chưa được nhà cung cấp xác nhận gửi");
        requirePartnership(c);
        var company = queries.findCompanyRepresentatives(c.getCustomerId());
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
        queries.updateContractReview(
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
            var representatives = queries.findCompanyRepresentatives(c.getCustomerId());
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
            } catch (JsonProcessingException e) {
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
            c.setSignedAt(Instant.now());
            contracts.save(c);
        } else require(d.reason() != null && !d.reason().isBlank(), "Cần ghi rõ lý do từ chối");
        queries.updateContractReviewForReview(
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
        var rows = queries.findContractReviewForAttachment(number);
        require(!rows.isEmpty(), "Hồ sơ chưa nộp");
        byte[] bytes = (byte[]) rows.get(0).get(authority ? "authority_pdf" : "signed_pdf");
        require(bytes != null, "Chưa có tài liệu");
        return bytes;
    }

    public void requireApproved(String shipment, String customer) {
        Integer count = queries.countB2bContracts(shipment, customer);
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
                                || partner.get().getEffectiveTo().isAfter(Instant.now()))
                        && (partner.get().getEffectiveFrom() == null
                                || !partner.get().getEffectiveFrom().isAfter(Instant.now())),
                "Doanh nghiệp cần có hợp đồng hợp tác chính thức còn hiệu lực trước khi làm việc từng" + " chuyến");
    }

    private void audit(String number, String event, String actor) {
        UUID eventId = UUID.randomUUID();
        queries.insertContractReviewHistory(eventId, event, actor, number);

        queries.insertBusinessEmailOutbox(eventId, "CONTRACT_" + event, number);
        if (traces != null) queries.updateBusinessEmailOutbox(traces.parent(), eventId);
    }

    private Map<String, Object> lock(String n) {
        var rows = queries.lockContractReview(n);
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
        try (var document = PDDocument.load(bytes)) {
            require(!document.isEncrypted() && document.getNumberOfPages() > 0, "PDF không được mã hóa");
            for (var object : document.getDocument().getObjects()) {
                if (object.getObject() instanceof COSDictionary dictionary) {
                    require(
                            !dictionary.containsKey(COSName.JS)
                                    && !dictionary.containsKey(COSName.JAVA_SCRIPT)
                                    && !dictionary.containsKey(COSName.OPEN_ACTION)
                                    && !dictionary.containsKey(COSName.EMBEDDED_FILES),
                            "PDF chứa hành động hoặc tệp nhúng, cần nộp tài liệu an toàn");
                }
            }
        } catch (IOException e) {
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
            @NotBlank @Size(max = 200) String representativeName,
            @Size(max = 500) String authorityReference,
            @Pattern(regexp = "[a-f0-9]{64}") @NotNull String documentSha256,
            @NotBlank @Size(max = 2_666_668) String signedPdfBase64,
            @Size(max = 2_666_668) String authorityPdfBase64) {}

    public record Decision(
            boolean approve,
            boolean companyRegistryChecked,
            boolean signerAuthorityChecked,
            boolean signatureValidated,
            boolean documentMatched,
            @Size(max = 2000) String evidenceReference,
            @Size(max = 2000) String reason) {}
}
