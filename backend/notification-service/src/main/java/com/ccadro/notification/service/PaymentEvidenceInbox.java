package com.ccadro.notification.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.notification.dto.request.PaymentEvidenceRequest;
import com.ccadro.notification.repository.custom.PaymentEvidenceInboxRepositoryCustom;
import com.ccadro.observability.TraceCarrier;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaymentEvidenceInbox {
    private final PaymentEvidenceInboxRepositoryCustom queries;

    @Autowired(required = false)
    private TraceCarrier traces;

    @Transactional
    public Map<String, Object> accept(UUID id, PaymentEvidenceRequest r) {
        if (!digest(r.snapshotJson()).equals(r.snapshotSha256())
                || !digest(r.htmlContent()).equals(r.htmlSha256())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Evidence checksum mismatch");
        }
        verifyOptionalPdf(r.contractPdfBase64(), r.contractPdfSha256(), "Contract PDF checksum mismatch");
        verifyOptionalPdf(r.receiptPdfBase64(), r.receiptPdfSha256(), "Receipt PDF checksum mismatch");

        queries.insertPaymentEmailInbox(
                id,
                r.recipientEmail(),
                r.subject(),
                r.snapshotJson(),
                r.snapshotSha256(),
                r.htmlContent(),
                r.htmlSha256(),
                r.contractNumber(),
                r.transactionCode(),
                r.contractPdfBase64(),
                r.contractPdfSha256(),
                r.receiptPdfBase64(),
                r.receiptPdfSha256());
        if (traces != null) queries.updatePaymentEmailInbox(traces.parent(), id);
        var row = queries.findPaymentEmailInbox(id);
        if (!Objects.equals(row.get("snapshot_sha256"), r.snapshotSha256())
                || !Objects.equals(row.get("html_sha256"), r.htmlSha256())
                || !Objects.equals(row.get("recipient_email"), r.recipientEmail())
                || !Objects.equals(row.get("subject"), r.subject())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Event ID already used for different evidence");
        }
        return status(id);
    }

    public Map<String, Object> status(UUID id) {
        var rows = queries.findPaymentEmailInboxForStatus(id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return rows.get(0);
    }

    @Transactional
    public void retry(UUID id) {
        int changed = queries.updatePaymentEmailInboxForRetry(id);
        if (changed == 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only failed deliveries may be retried; reconcile ambiguous outcomes separately");
        }
    }

    private static void verifyOptionalPdf(String base64, String expectedSha256, String errorMessage) {
        if (base64 == null || base64.isBlank() || expectedSha256 == null || expectedSha256.isBlank()) {
            return;
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, errorMessage);
        }
        if (!digestBytes(decoded).equals(expectedSha256)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, errorMessage);
        }
    }

    public static String digest(String data) {
        return digestBytes(data.getBytes(StandardCharsets.UTF_8));
    }

    public static String digestBytes(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
