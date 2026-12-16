package com.ccadro.identity.service;

import java.util.*;

import jakarta.validation.constraints.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.identity.dto.request.CompanyRequest;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.security.IdentityAccess;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CompanyApplicationService {
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ccadro.observability.TraceCarrier traces;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final UserRepository users;
    private final CompanyService companies;

    @Transactional(readOnly = true)
    @PreAuthorize(IdentityAccess.COMPANY_SELF_READ)
    public Map<String, Object> mine(String actor) {
        var user = users.findByUsername(actor).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getCompanyId() != null) {
            var rows = jdbc.queryForList(
                    "SELECT company_code,company_name,kyc_status FROM companies WHERE id=? AND" + " is_deleted=false",
                    user.getCompanyId());
            if (!rows.isEmpty()) {
                var result = new HashMap<String, Object>(rows.get(0));
                result.put("status", "COMPANY_LINKED");
                return result;
            }
        }
        var rows = jdbc.queryForList(
                "SELECT id, status, CAST(profile_json AS CHAR) AS profile_json, submitted_at,"
                        + " reviewed_at, rejection_reason FROM company_applications WHERE"
                        + " applicant_username = ?",
                actor);
        return rows.isEmpty() ? Map.of("status", "NOT_REGISTERED") : rows.get(0);
    }

    @Transactional
    @PreAuthorize(IdentityAccess.COMPANY_SELF_WRITE)
    public Map<String, Object> submit(String actor, Application a) {
        var user = users.findByUsername(actor).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        require(user.getCompanyId() == null, "Tài khoản đã liên kết doanh nghiệp, liên hệ quản trị để cập nhật hồ sơ");
        // Serializes submissions by this applicant, including the first submission.
        jdbc.queryForList("SELECT id FROM users WHERE username=? FOR UPDATE", actor);
        var existing = jdbc.queryForList(
                "SELECT id,status FROM company_applications WHERE applicant_username=? FOR UPDATE", actor);
        require(existing.isEmpty() || "REJECTED".equals(existing.get(0).get("status")), "Hồ sơ đang được xử lý");
        byte[] registration = pdf(a.registrationPdfBase64()), authority = pdf(a.authorityPdfBase64());
        String profile;
        try {
            profile = json.writeValueAsString(Map.of(
                    "companyName",
                    a.companyName().trim(),
                    "taxCode",
                    a.taxCode().trim().replace("-", ""),
                    "businessLicenseNumber",
                    a.businessLicenseNumber().trim(),
                    "companyEmail",
                    a.companyEmail().trim(),
                    "companyPhone",
                    a.companyPhone().trim(),
                    "address",
                    a.address().trim(),
                    "representativeName",
                    a.representativeName().trim(),
                    "representativeTitle",
                    a.representativeTitle().trim()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        UUID id = existing.isEmpty()
                ? UUID.randomUUID()
                : com.ccadro.database.SqlValues.uuid(existing.get(0).get("id"));
        jdbc.update(
                """
INSERT INTO company_applications (id,
               applicant_username, profile_json, registration_pdf, authority_pdf)
VALUES (?, ?, CAST(? AS JSON), ?, ?) ON DUPLICATE KEY UPDATE status='PENDING_REVIEW',profile_json=VALUES(profile_json),

                                                                                                        registration_pdf=VALUES(registration_pdf),
                                                                                                                               authority_pdf=VALUES(authority_pdf),submitted_at=now(),
                                                                                                                                                                   reviewed_by=NULL,
                                                                                                                                                                   reviewed_at=NULL,
                                                                                                                                                                   review_reference=NULL,
                                                                                                                                                                   rejection_reason=NULL
""",
                id,
                actor,
                profile,
                registration,
                authority);
        audit(id, actor, "SUBMITTED");
        return mine(actor);
    }

    @Transactional(readOnly = true)
    @PreAuthorize(IdentityAccess.ADMIN)
    public List<Map<String, Object>> pending() {
        return jdbc.queryForList(
                """
SELECT id, applicant_username, status, CAST(profile_json AS CHAR) AS profile_json, submitted_at
FROM company_applications
WHERE status = 'PENDING_REVIEW'
ORDER BY CASE WHEN submitted_at IS NULL THEN 1 ELSE 0
         END, submitted_at
""");
    }

    @Transactional
    @PreAuthorize(IdentityAccess.ADMIN)
    public Map<String, Object> review(UUID id, String actor, Decision d)
            throws com.fasterxml.jackson.core.JsonProcessingException {
        var rows = jdbc.queryForList("SELECT * FROM company_applications WHERE id=? FOR UPDATE", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row = rows.get(0);
        require("PENDING_REVIEW".equals(row.get("status")), "Hồ sơ không còn chờ duyệt");
        require(!actor.equals(row.get("applicant_username")), "Người nộp không được tự duyệt hồ sơ");
        if (d.approve()) {
            require(
                    d.registryChecked() && d.authorityChecked() && d.contactVerified(),
                    "Cần xác minh đăng ký doanh nghiệp, thẩm quyền và liên hệ độc lập");
            require(d.evidenceReference() != null && !d.evidenceReference().isBlank(), "Cần lưu biên bản xác minh");
            var profile = json.readTree(row.get("profile_json").toString());
            var request = new CompanyRequest();
            request.setCompanyCode(
                    "BIZ-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT));
            request.setCompanyName(profile.path("companyName").asText());
            request.setTaxCode(profile.path("taxCode").asText());
            request.setBusinessLicenseNumber(
                    profile.path("businessLicenseNumber").asText());
            request.setCompanyEmail(profile.path("companyEmail").asText());
            request.setCompanyPhone(profile.path("companyPhone").asText());
            request.setHeadquartersAddress(profile.path("address").asText());
            request.setRepresentativeName(profile.path("representativeName").asText());
            request.setRepresentativeTitle(profile.path("representativeTitle").asText());
            request.setKycStatus("VERIFIED");
            Integer duplicates = jdbc.queryForObject(
                    "SELECT count(*) FROM companies WHERE regexp_replace(tax_code,'[^0-9]','')=?",
                    Integer.class,
                    request.getTaxCode());
            require(
                    duplicates != null && duplicates == 0,
                    "Mã số thuế đã có hồ sơ doanh nghiệp. Liên hệ quản trị để được liên kết đúng công ty.");
            var applicant = users.findByUsername(row.get("applicant_username").toString())
                    .orElseThrow();
            require(applicant.getCompanyId() == null, "Người nộp đã liên kết doanh nghiệp");
            var company = companies.createCompany(request);
            applicant.setCompanyId(company.getId());
            applicant.setCustomerId(company.getCompanyCode());
            users.saveAndFlush(applicant);
            jdbc.update("UPDATE company_applications SET company_id=? WHERE id=?", company.getId(), id);
        } else require(d.reason() != null && !d.reason().isBlank(), "Cần ghi lý do yêu cầu bổ sung");
        jdbc.update(
                "UPDATE company_applications SET"
                        + " status=?,reviewed_by=?,reviewed_at=now(),review_reference=?,rejection_reason=?"
                        + " WHERE id=?",
                d.approve() ? "APPROVED" : "REJECTED",
                actor,
                d.evidenceReference(),
                d.approve() ? null : d.reason(),
                id);
        audit(id, actor, d.approve() ? "APPROVED" : "REJECTED");
        return Map.of("status", d.approve() ? "APPROVED" : "REJECTED");
    }

    @Transactional(readOnly = true)
    @PreAuthorize(IdentityAccess.ADMIN)
    public String attachment(UUID id, boolean authority) {
        var rows = jdbc.queryForList("SELECT registration_pdf,authority_pdf FROM company_applications WHERE id=?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return Base64.getEncoder()
                .encodeToString((byte[]) rows.get(0).get(authority ? "authority_pdf" : "registration_pdf"));
    }

    private void audit(UUID id, String actor, String event) {
        UUID eventId = UUID.randomUUID();
        jdbc.update(
                """
INSERT INTO company_application_history(id,
              application_id, actor, event_type, review_reference, rejection_reason, profile_json, registration_pdf,
              authority_pdf)
SELECT ?,id,?,?,review_reference,rejection_reason,profile_json,registration_pdf,authority_pdf
FROM company_applications
WHERE id=?
""",
                eventId,
                actor,
                event,
                id);

        String type = "SUBMITTED".equals(event) ? "COMPANY_APPLICATION_RECEIVED" : "COMPANY_APPLICATION_" + event;
        jdbc.update(
                """
INSERT INTO business_email_outbox (id,
               event_type, aggregate_reference, recipient_email, payload_json)
SELECT ?, ?, CAST(a.id AS CHAR), u.email,
       JSON_OBJECT('companyName', a.profile_json ->> '$.companyName', 'reason', a.rejection_reason)
FROM company_applications AS a
JOIN users AS u ON u.username = a.applicant_username
WHERE a.id = ?
  AND u.email IS NOT NULL
  AND CHAR_LENGTH(TRIM(u.email)) > 0 ON DUPLICATE KEY
  UPDATE id=business_email_outbox.id
""",
                eventId,
                type,
                id);
        if (traces != null)
            jdbc.update("UPDATE business_email_outbox SET traceparent=? WHERE id=?", traces.parent(), eventId);
    }

    private static byte[] pdf(String value) {
        byte[] data;
        try {
            data = Base64.getDecoder().decode(value);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PDF không hợp lệ");
        }
        require(
                data.length > 5
                        && data.length <= 2_000_000
                        && new String(data, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-"),
                "Chỉ nhận PDF tối đa 2 MB");
        return data;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    public record Application(
            @NotBlank @Size(max = 200) String companyName,
            @NotBlank @Pattern(regexp = "[0-9]{10}(-?[0-9]{3})?") String taxCode,
            @NotBlank @Size(max = 80) String businessLicenseNumber,
            @NotBlank @Email @Size(max = 120) String companyEmail,
            @NotBlank @Size(max = 30) String companyPhone,
            @NotBlank @Size(max = 1000) String address,
            @NotBlank @Size(max = 120) String representativeName,
            @NotBlank @Size(max = 100) String representativeTitle,
            @NotBlank @Size(max = 2666668) String registrationPdfBase64,
            @NotBlank @Size(max = 2666668) String authorityPdfBase64) {}

    public record Decision(
            boolean approve,
            boolean registryChecked,
            boolean authorityChecked,
            boolean contactVerified,
            @Size(max = 2000) String evidenceReference,
            @Size(max = 2000) String reason) {}
}
