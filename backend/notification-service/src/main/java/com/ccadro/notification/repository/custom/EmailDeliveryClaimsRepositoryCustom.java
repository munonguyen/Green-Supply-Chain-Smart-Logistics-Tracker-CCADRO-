package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ccadro.notification.repository.projection.EmailInbox;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface EmailDeliveryClaimsRepositoryCustom {
    int markStaleDeliveries(int timeout, EmailInbox inbox);

    int updatePaymentEmailInbox(int timeout);

    List<Map<String, Object>> lockPaymentEmailInbox();

    int updatePaymentEmailInboxForClaimCallbacks(String callbackClaimToken, Object eventId);

    int updatePaymentEmailInboxForCompleteCallback(long version, Object eventId, String callbackClaimToken);

    int updatePaymentEmailInboxForFailCallback(Object eventId, String callbackClaimToken);

    List<Map<String, Object>> lockPendingDeliveries(EmailInbox inbox, UUID id);

    int markDeliveryProcessing(Object where, EmailInbox inbox);
}
