package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentEvidenceRepositoryCustom {
    List<Map<String, Object>> findContractReview(String contractNumber);

    int insertPaymentEvidence(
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
            String kafkaTopic);

    List<Map<String, Object>> findPaymentEvidence(String transactionCode);

    int updatePaymentEvidence(Object id);

    int updateOutboxEvent(String aggregateType, Object aggregateId);
}
