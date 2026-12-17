package com.ccadro.payment.service;

import java.util.LinkedHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import com.ccadro.payment.configuration.EvidenceProperties;
import com.ccadro.payment.repository.custom.PaymentEvidenceRelayRepositoryCustom;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class PaymentEvidenceRelay {
    private final PaymentEvidenceRelayRepositoryCustom queries;

    @Autowired(required = false)
    private RestClient.Builder traceRestClient;

    private RestClient.Builder observedClient() {
        return traceRestClient == null ? RestClient.builder() : traceRestClient.clone();
    }

    private final EvidenceProperties properties;

    @Scheduled(fixedDelayString = "${ccadro.evidence.poll-ms:15000}")
    @Transactional
    public void relay() {
        if (properties.getInternalToken().isBlank()) return;

        var rows = queries.lockPaymentEvidence(properties.isKafkaEnabled());
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(10000);
        var client = observedClient()
                .baseUrl(properties.getNotificationUrl())
                .requestFactory(factory)
                .build();
        for (var row : rows) {
            try {
                var body = new LinkedHashMap<String, Object>();
                body.put("recipientEmail", row.get("recipient_email"));
                body.put(
                        "subject",
                        "[CCADRO Legal] Xác nhận thanh toán & Hợp đồng vận tải " + row.get("transaction_code"));
                body.put("snapshotJson", row.get("snapshot_json"));
                body.put("snapshotSha256", row.get("snapshot_sha256"));
                body.put("htmlContent", row.get("html_content"));
                body.put("htmlSha256", row.get("html_sha256"));
                if (row.get("contract_number") != null) body.put("contractNumber", row.get("contract_number"));
                if (row.get("transaction_code") != null) body.put("transactionCode", row.get("transaction_code"));
                if (row.get("contract_pdf_base64") != null)
                    body.put("contractPdfBase64", row.get("contract_pdf_base64"));
                if (row.get("contract_pdf_sha256") != null)
                    body.put("contractPdfSha256", row.get("contract_pdf_sha256"));
                if (row.get("receipt_pdf_base64") != null) body.put("receiptPdfBase64", row.get("receipt_pdf_base64"));
                if (row.get("receipt_pdf_sha256") != null) body.put("receiptPdfSha256", row.get("receipt_pdf_sha256"));
                client.put()
                        .uri("/internal/payment-evidence/{id}", row.get("id"))
                        .header("X-Internal-Token", properties.getInternalToken())
                        .body(body)
                        .retrieve()
                        .toBodilessEntity();
                queries.updatePaymentEvidence(row.get("id"));
            } catch (Exception e) {
                int attempts = ((Number) row.get("attempts")).intValue() + 1;
                queries.updatePaymentEvidenceForRelay(
                        attempts,
                        attempts >= properties.getMaxAttempts() ? "FAILED" : "PENDING",
                        properties.getRetrySeconds(),
                        "Notification service unavailable; retry required",
                        row.get("id"));
            }
        }
    }
}
