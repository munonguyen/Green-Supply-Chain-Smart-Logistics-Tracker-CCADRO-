package com.ccadro.identity.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class CompanyRepositoryCustomImpl implements CompanyRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findCompanies(UUID companyId) {
        return jdbc.queryForList(
                "SELECT company_code,company_name,kyc_status FROM companies WHERE id=? AND" + " is_deleted=false",
                companyId);
    }

    @Override
    public List<Map<String, Object>> findCompanyApplications(String actor) {
        return jdbc.queryForList(
                "SELECT id, status, CAST(profile_json AS CHAR) AS profile_json, submitted_at,"
                        + " reviewed_at, rejection_reason FROM company_applications WHERE"
                        + " applicant_username = ?",
                actor);
    }

    @Override
    public List<Map<String, Object>> lockUsers(String actor) {
        return jdbc.queryForList("SELECT id FROM users WHERE username=? FOR UPDATE", actor);
    }

    @Override
    public List<Map<String, Object>> lockCompanyApplications(String actor) {
        return jdbc.queryForList(
                "SELECT id,status FROM company_applications WHERE applicant_username=? FOR UPDATE", actor);
    }

    @Override
    public int insertCompanyApplications(UUID id, String actor, String profile, byte[] registration, byte[] authority) {
        return jdbc.update(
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
    }

    @Override
    public List<Map<String, Object>> findCompanyApplicationsForPending() {
        return jdbc.queryForList(
                """
SELECT id, applicant_username, status, CAST(profile_json AS CHAR) AS profile_json, submitted_at
FROM company_applications
WHERE status = 'PENDING_REVIEW'
ORDER BY CASE WHEN submitted_at IS NULL THEN 1 ELSE 0
         END, submitted_at
""");
    }

    @Override
    public List<Map<String, Object>> lockCompanyApplicationsForReview(UUID id) {
        return jdbc.queryForList("SELECT * FROM company_applications WHERE id=? FOR UPDATE", id);
    }

    @Override
    public Integer countCompanies(String taxCode) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM companies WHERE regexp_replace(tax_code,'[^0-9]','')=?", Integer.class, taxCode);
    }

    @Override
    public int updateCompanyApplications(UUID id, UUID id2) {
        return jdbc.update("UPDATE company_applications SET company_id=? WHERE id=?", id, id2);
    }

    @Override
    public int updateCompanyApplicationsForReview(
            Object status, String actor, String evidenceReference, Object reason, UUID id) {
        return jdbc.update(
                "UPDATE company_applications SET"
                        + " status=?,reviewed_by=?,reviewed_at=now(),review_reference=?,rejection_reason=?"
                        + " WHERE id=?",
                status,
                actor,
                evidenceReference,
                reason,
                id);
    }

    @Override
    public List<Map<String, Object>> findCompanyApplicationsForAttachment(UUID id) {
        return jdbc.queryForList("SELECT registration_pdf,authority_pdf FROM company_applications WHERE id=?", id);
    }

    @Override
    public int insertCompanyApplicationHistory(UUID eventId, String actor, String event, UUID id) {
        return jdbc.update(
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
    }

    @Override
    public int insertBusinessEmailOutbox(UUID eventId, String type, UUID id) {
        return jdbc.update(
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
    }

    @Override
    public int updateBusinessEmailOutbox(String parent, UUID eventId) {
        return jdbc.update("UPDATE business_email_outbox SET traceparent=? WHERE id=?", parent, eventId);
    }
}
