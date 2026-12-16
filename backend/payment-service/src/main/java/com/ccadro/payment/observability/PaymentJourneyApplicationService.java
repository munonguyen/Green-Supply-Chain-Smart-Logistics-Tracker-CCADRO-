package com.ccadro.payment.observability;

import java.time.Instant;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.service.FinancialActorAccess;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentJourneyApplicationService {
    private final JdbcTemplate jdbc;
    private final FinancialActorAccess access;
    private final PaymentProperties properties;

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Map<String, Object> journey(String code, ServiceActor caller) {
        var rows = jdbc.queryForList(
                """
SELECT transaction_code,invoice_number,shipment_code,customer_id,payment_status,base_freight_vnd,green_esg_discount_vnd,
       vat_amount_vnd,total_amount_vnd,confirmation_source,paid_at,created_at,refunded_at,refund_reference,refunded_amount_vnd
FROM payment_transactions
WHERE transaction_code=?
  AND NOT is_deleted
""",
                code);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var invoice = rows.get(0);
        access.requireCustomer(invoice.get("customer_id").toString(), caller.username(), caller.scope());
        var contracts = jdbc.queryForList(
                """
            SELECT c.contract_number,r.status AS review_status,r.reviewed_at
            FROM b2b_contracts c
            LEFT JOIN contract_review r USING(contract_number)
            WHERE c.shipment_code=?
              AND c.customer_id=?
              AND NOT c.is_deleted
            ORDER BY c.created_at DESC,c.id DESC
            LIMIT 1
            """,
                invoice.get("shipment_code"),
                invoice.get("customer_id"));
        Map<String, Object> contract = contracts.isEmpty() ? Map.of() : contracts.get(0);
        boolean approved = "APPROVED".equals(contract.get("review_status"));
        var evidence = jdbc.queryForList(
                """
SELECT e.id,e.delivery_status,e.created_at,i.status AS inbox_status,i.accepted_at,i.attempts,
       i.status_callback_pending
FROM payment_evidence e
LEFT JOIN payment_email_inbox i ON i.event_id=e.id
WHERE e.transaction_code=?
""",
                code);
        Map<String, Object> delivery = evidence.isEmpty() ? Map.of() : evidence.get(0);
        boolean proof = Set.of(
                                "VERIFIED_PAYOS_WEBHOOK",
                                "VERIFIED_PAYOS_RECONCILE",
                                "VERIFIED_PAYOS_LATE",
                                "VERIFIED_WEBHOOK",
                                "MANUAL_RECONCILIATION")
                        .contains(Objects.toString(invoice.get("confirmation_source"), ""))
                && !evidence.isEmpty();
        boolean configured = !properties.getPayosClientId().isBlank()
                && !properties.getPayosApiKey().isBlank()
                && !properties.getPayosChecksumKey().isBlank()
                && !properties.getPayosReturnUrl().isBlank()
                && !properties.getPayosCancelUrl().isBlank();
        boolean pending = "PENDING".equals(invoice.get("payment_status"));
        var providerRows = jdbc.queryForList(
                "SELECT provider_state,reconciliation_status,amount_paid_vnd,last_checked_at,CASE WHEN provider_state IN ('CANCELLED','EXPIRED') AND amount_paid_vnd=0 AND last_checked_at>DATE_SUB(now(),INTERVAL 5 MINUTE) THEN 1 ELSE 0 END AS can_cancel FROM payos_orders WHERE transaction_code=?",
                code);
        Map<String, Object> provider = providerRows.isEmpty() ? Map.of() : providerRows.get(0);
        boolean review = "REVIEW_REQUIRED".equals(provider.get("reconciliation_status"));
        var result = new LinkedHashMap<String, Object>();
        result.put("provider", provider);
        result.put("hasProviderOrder", !provider.isEmpty());
        result.put(
                "canCancel",
                Set.of("PENDING", "NET30_CREDIT").contains(invoice.get("payment_status"))
                        && (provider.isEmpty()
                                || (provider.get("can_cancel") instanceof Number n && n.intValue() == 1)));
        result.put("canReconcile", !provider.isEmpty() && configured);
        result.put("observedAt", Instant.now());
        result.put("invoice", invoice);
        result.put("contract", contract);
        result.put("email", delivery);
        result.put("contractApproved", approved);
        result.put("gatewayConfigured", configured);
        result.put(
                "canCheckout",
                pending
                        && approved
                        && configured
                        && (!review || "UNKNOWN".equals(provider.get("provider_state")))
                        && !"PAID".equals(provider.get("provider_state")));
        result.put("paymentEvidenceAvailable", proof && "PAID".equals(invoice.get("payment_status")));
        result.put("needsReconciliation", review || ("PAID".equals(invoice.get("payment_status")) && !proof));
        result.put("signatureVerification", "INDEPENDENT_REVIEW");
        return result;
    }
}
