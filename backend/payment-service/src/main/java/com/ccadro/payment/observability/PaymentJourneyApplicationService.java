package com.ccadro.payment.observability;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.repository.custom.PaymentJourneyRepositoryCustom;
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
    private final PaymentJourneyRepositoryCustom queries;

    private final FinancialActorAccess access;
    private final PaymentProperties properties;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Map<String, Object> journey(String code, ServiceActor caller) {
        var rows = queries.findPaymentTransactions(code);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var invoice = rows.get(0);
        access.requireCustomer(invoice.get("customer_id").toString(), caller.username(), caller.scope());
        var contracts = queries.findB2bContracts(invoice.get("shipment_code"), invoice.get("customer_id"));
        Map<String, Object> contract = contracts.isEmpty() ? Map.of() : contracts.get(0);
        boolean approved = "APPROVED".equals(contract.get("review_status"));
        var evidence = queries.findPaymentEvidence(code);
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
        var providerRows = queries.findPayosOrders(code);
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
