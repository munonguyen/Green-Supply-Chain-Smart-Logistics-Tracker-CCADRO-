package com.ccadro.identity.service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.database.utils.SqlValues;
import com.ccadro.identity.dto.request.CompanyRequest;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.repository.custom.CompanyRepositoryCustom;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.observability.TraceCarrier;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CompanyApplicationService {
    private final CompanyRepositoryCustom queries;

    @Autowired(required = false)
    private TraceCarrier traces;

    private final ObjectMapper json;
    private final UserRepository users;
    private final CompanyService companies;

    @Transactional(readOnly = true)
    @PreAuthorize(IdentityAccess.COMPANY_SELF_READ)
    public Map<String, Object> mine(String actor) {
        var user = users.findByUsername(actor).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getCompanyId() != null) {
            var rows = queries.findCompanies(user.getCompanyId());
            if (!rows.isEmpty()) {
                var result = new HashMap<String, Object>(rows.get(0));
                result.put("status", "COMPANY_LINKED");
                return result;
            }
        }
        var rows = queries.findCompanyApplications(actor);
        return rows.isEmpty() ? Map.of("status", "NOT_REGISTERED") : rows.get(0);
    }

    @Transactional
    @PreAuthorize(IdentityAccess.COMPANY_SELF_WRITE)
    public Map<String, Object> submit(String actor, Application a) {
        var user = users.findByUsername(actor).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        require(user.getCompanyId() == null, "Tài khoản đã liên kết doanh nghiệp, liên hệ quản trị để cập nhật hồ sơ");
        // Serializes submissions by this applicant, including the first submission.
        queries.lockUsers(actor);
        var existing = queries.lockCompanyApplications(actor);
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
                : SqlValues.uuid(existing.get(0).get("id"));
        queries.insertCompanyApplications(id, actor, profile, registration, authority);
        audit(id, actor, "SUBMITTED");
        return mine(actor);
    }

    @Transactional(readOnly = true)
    @PreAuthorize(IdentityAccess.ADMIN)
    public List<Map<String, Object>> pending() {
        return queries.findCompanyApplicationsForPending();
    }

    @Transactional
    @PreAuthorize(IdentityAccess.ADMIN)
    public Map<String, Object> review(UUID id, String actor, Decision d) throws JsonProcessingException {
        var rows = queries.lockCompanyApplicationsForReview(id);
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
            Integer duplicates = queries.countCompanies(request.getTaxCode());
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
            queries.updateCompanyApplications(company.getId(), id);
        } else require(d.reason() != null && !d.reason().isBlank(), "Cần ghi lý do yêu cầu bổ sung");
        queries.updateCompanyApplicationsForReview(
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
        var rows = queries.findCompanyApplicationsForAttachment(id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return Base64.getEncoder()
                .encodeToString((byte[]) rows.get(0).get(authority ? "authority_pdf" : "registration_pdf"));
    }

    private void audit(UUID id, String actor, String event) {
        UUID eventId = UUID.randomUUID();
        queries.insertCompanyApplicationHistory(eventId, actor, event, id);

        String type = "SUBMITTED".equals(event) ? "COMPANY_APPLICATION_RECEIVED" : "COMPANY_APPLICATION_" + event;
        queries.insertBusinessEmailOutbox(eventId, type, id);
        if (traces != null) queries.updateBusinessEmailOutbox(traces.parent(), eventId);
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
                        && new String(data, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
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
