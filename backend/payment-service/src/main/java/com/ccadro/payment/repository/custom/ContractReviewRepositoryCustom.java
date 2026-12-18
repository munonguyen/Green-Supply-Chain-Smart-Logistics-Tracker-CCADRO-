package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ContractReviewRepositoryCustom {
    List<Map<String, Object>> findCompanies(String customerId);

    int insertContractReview(
            String number, String actor, String email, String snapshot, String documentSha256, byte[] issuedPdf);

    int insertContractMailOutbox(UUID id, String number, Object recipientEmail, Object documentSnapshot);

    int updateContractMailOutbox(String parent, String number);

    List<Map<String, Object>> findContractReview(String number);

    List<Map<String, Object>> findContractReviewForDocument(String number);

    boolean hasPortalReceipt(String number, String actor, String documentSha256);

    int insertPortalReceipt(String number, String actor, String documentSha256);

    Integer countContractMailOutbox(String number);

    List<Map<String, Object>> findCompanyRepresentatives(String customerId);

    int updateContractReview(
            String actor,
            String representativeName,
            String authorityReference,
            byte[] signed,
            String signedPdfSha256,
            String textCheck,
            boolean digitalSignature,
            String documentSha256,
            String number);

    int updateContractReviewForReview(
            Object status,
            String actor,
            String evidenceReference,
            Object reason,
            Object verificationMethod,
            String number);

    List<Map<String, Object>> findContractReviewForAttachment(String number);

    Integer countB2bContracts(String shipment, String customer);

    int insertContractReviewHistory(UUID eventId, String event, String actor, String number);

    int insertBusinessEmailOutbox(UUID eventId, String payload, String number);

    int updateBusinessEmailOutbox(String parent, UUID eventId);

    List<Map<String, Object>> lockContractReview(String n);
}
