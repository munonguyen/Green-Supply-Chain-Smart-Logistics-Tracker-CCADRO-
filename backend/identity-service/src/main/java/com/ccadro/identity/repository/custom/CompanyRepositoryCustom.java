package com.ccadro.identity.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.*;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface CompanyRepositoryCustom {
    List<Map<String, Object>> findCompanies(UUID companyId);

    List<Map<String, Object>> findCompanyApplications(String actor);

    List<Map<String, Object>> lockUsers(String actor);

    List<Map<String, Object>> lockCompanyApplications(String actor);

    int insertCompanyApplications(UUID id, String actor, String profile, byte[] registration, byte[] authority);

    List<Map<String, Object>> findCompanyApplicationsForPending();

    List<Map<String, Object>> lockCompanyApplicationsForReview(UUID id);

    Integer countCompanies(String taxCode);

    int updateCompanyApplications(UUID id, UUID id2);

    int updateCompanyApplicationsForReview(
            Object status, String actor, String evidenceReference, Object reason, UUID id);

    List<Map<String, Object>> findCompanyApplicationsForAttachment(UUID id);

    int insertCompanyApplicationHistory(UUID eventId, String actor, String event, UUID id);

    int insertBusinessEmailOutbox(UUID eventId, String type, UUID id);

    int updateBusinessEmailOutbox(String parent, UUID eventId);
}
