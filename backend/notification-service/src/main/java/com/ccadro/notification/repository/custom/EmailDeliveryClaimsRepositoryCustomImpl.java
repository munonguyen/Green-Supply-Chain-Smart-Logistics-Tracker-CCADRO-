package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.notification.repository.projection.EmailInbox;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class EmailDeliveryClaimsRepositoryCustomImpl implements EmailDeliveryClaimsRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int markStaleDeliveries(int timeout, EmailInbox inbox) {
        return jdbc.update(
                "UPDATE "
                        + inbox.table
                        + " SET status='REVIEW_REQUIRED',last_error='Interrupted delivery; check provider"
                        + " before retry'"
                        + (inbox == EmailInbox.PAYMENT ? ",status_callback_pending=true" : "")
                        + " WHERE status='PROCESSING' AND processing_started_at<now(6)-INTERVAL ? SECOND",
                timeout);
    }

    @Override
    public int updatePaymentEmailInbox(int timeout) {
        return jdbc.update(
                "UPDATE payment_email_inbox SET callback_claim_token=NULL,callback_claimed_at=NULL"
                        + " WHERE callback_claimed_at<now(6)-INTERVAL ? SECOND",
                timeout);
    }

    @Override
    public List<Map<String, Object>> lockPaymentEmailInbox() {
        return jdbc.queryForList("SELECT * FROM payment_email_inbox WHERE status_callback_pending AND"
                + " callback_claim_token IS NULL AND callback_next_attempt_at<=now(6) AND"
                + " status IN ('PROVIDER_ACCEPTED','REVIEW_REQUIRED','FAILED') ORDER BY"
                + " callback_next_attempt_at,created_at,event_id LIMIT 5 FOR UPDATE SKIP"
                + " LOCKED");
    }

    @Override
    public int updatePaymentEmailInboxForClaimCallbacks(String callbackClaimToken, Object eventId) {
        return jdbc.update(
                "UPDATE payment_email_inbox SET callback_claim_token=?,callback_claimed_at=now(6)"
                        + " WHERE event_id=?",
                callbackClaimToken,
                eventId);
    }

    @Override
    public int updatePaymentEmailInboxForCompleteCallback(long version, Object eventId, String callbackClaimToken) {
        return jdbc.update(
                "UPDATE payment_email_inbox SET"
                        + " status_callback_pending=IF(status_version=?,false,status_callback_pending),callback_claim_token=NULL,callback_claimed_at=NULL"
                        + " WHERE event_id=? AND callback_claim_token=?",
                version,
                eventId,
                callbackClaimToken);
    }

    @Override
    public int updatePaymentEmailInboxForFailCallback(Object eventId, String callbackClaimToken) {
        return jdbc.update(
                "UPDATE payment_email_inbox SET"
                        + " callback_claim_token=NULL,callback_claimed_at=NULL,callback_next_attempt_at=now(6)+INTERVAL"
                        + " 60 SECOND WHERE event_id=? AND callback_claim_token=?",
                eventId,
                callbackClaimToken);
    }

    @Override
    public List<Map<String, Object>> lockPendingDeliveries(EmailInbox inbox, UUID id) {
        String sql = "SELECT * FROM " + inbox.table
                + " WHERE status='PENDING' AND next_attempt_at<=now(6)"
                + (id == null ? "" : " AND " + inbox.key + "=?")
                + " ORDER BY created_at LIMIT 5 FOR UPDATE SKIP LOCKED";
        return id == null ? jdbc.queryForList(sql) : jdbc.queryForList(sql, id);
    }

    @Override
    public int markDeliveryProcessing(Object where, EmailInbox inbox) {
        return jdbc.update(
                "UPDATE "
                        + inbox.table
                        + " SET status='PROCESSING',processing_started_at=now(6),attempts=attempts+1"
                        + " WHERE "
                        + inbox.key
                        + "=?",
                where);
    }
}
