package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentEvidenceInboxRepositoryCustom {
    int insertPaymentEmailInbox(
            UUID id,
            String recipientEmail,
            String subject,
            String snapshotJson,
            String snapshotSha256,
            String htmlContent,
            String htmlSha256,
            String contractNumber,
            String transactionCode,
            String contractPdfBase64,
            String contractPdfSha256,
            String receiptPdfBase64,
            String receiptPdfSha256);

    int updatePaymentEmailInbox(String parent, UUID id);

    Map<String, Object> findPaymentEmailInbox(UUID id);

    List<Map<String, Object>> findPaymentEmailInboxForStatus(UUID id);

    int updatePaymentEmailInboxForRetry(UUID id);
}
