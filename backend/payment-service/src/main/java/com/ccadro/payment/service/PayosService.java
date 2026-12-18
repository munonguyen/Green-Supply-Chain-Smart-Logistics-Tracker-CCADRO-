package com.ccadro.payment.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.observability.FinancialOperation;
import com.ccadro.payment.observability.FinancialWorkflow;
import com.ccadro.payment.repository.PaymentTransactionRepository;
import com.ccadro.payment.repository.custom.PayosRepositoryCustom;
import com.fasterxml.jackson.databind.JsonNode;

@Service
public class PayosService {
    private final PayosRepositoryCustom queries;
    private final PaymentProperties properties;
    private final PaymentTransactionRepository payments;
    private final ContractReviewService reviews;
    private final FinancialActorAccess access;
    private final PaymentEvidenceService evidence;
    private final TransactionTemplate transaction;
    private final TransactionTemplate independent;
    private final RestClient client;

    @Autowired(required = false)
    private FinancialWorkflow workflow;

    @Autowired
    public PayosService(
            PaymentProperties properties,
            PaymentTransactionRepository payments,
            ContractReviewService reviews,
            FinancialActorAccess access,
            PaymentEvidenceService evidence,
            PayosRepositoryCustom queries,
            PlatformTransactionManager manager,
            RestClient.Builder builder) {
        this(properties, payments, reviews, access, evidence, queries, manager, createClient(properties, builder));
    }

    PayosService(
            PaymentProperties properties,
            PaymentTransactionRepository payments,
            ContractReviewService reviews,
            FinancialActorAccess access,
            PaymentEvidenceService evidence,
            PayosRepositoryCustom queries,
            PlatformTransactionManager manager,
            RestClient client) {
        this.properties = properties;
        this.payments = payments;
        this.reviews = reviews;
        this.access = access;
        this.evidence = evidence;
        this.queries = queries;
        transaction = new TransactionTemplate(manager);
        independent = new TransactionTemplate(manager);
        independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.client = client;
    }

    private static RestClient createClient(PaymentProperties properties, RestClient.Builder builder) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(10000);
        return builder.baseUrl(properties.getPayosBaseUrl())
                .requestFactory(factory)
                .defaultHeader("x-client-id", properties.getPayosClientId())
                .defaultHeader("x-api-key", properties.getPayosApiKey())
                .build();
    }

    @FinancialOperation("PAYOS_CHECKOUT")
    public Map<String, Object> checkout(String code, String actor, String scope) {
        configured();
        // The invoice lock covers validation and durable order reservation together. Settlement
        // uses the same lock, so it cannot reprice an invoice between these two operations.
        Map<String, Object> order = independent.execute(status -> {
            var tx = payments.findByTransactionCode(code)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            access.requireCustomer(tx.getCustomerId(), actor, scope);
            if (Boolean.TRUE.equals(tx.getIsDeleted()) || !"PENDING".equals(tx.getPaymentStatus()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Chỉ thanh toán hóa đơn đang chờ");
            reviews.requireApproved(tx.getShipmentCode(), tx.getCustomerId());
            requireContractPrice(tx);
            queries.insertPayosOrders(code, tx.getTotalAmountVnd(), tx.getShipmentCode(), tx.getCustomerId());
            var existing = queries.findPayosOrders(tx.getCustomerId(), tx.getShipmentCode());
            if (existing.isEmpty() || !code.equals(existing.get(0).get("transaction_code")))
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Vận đơn đã có hóa đơn PayOS. Mở hóa đơn hiện có để tiếp tục.");
            var reserved = existing.get(0);
            if (((Number) reserved.get("amount_vnd")).longValue() != tx.getTotalAmountVnd()
                    || ("REVIEW_REQUIRED".equals(reserved.get("reconciliation_status"))
                            && !"UNKNOWN".equals(reserved.get("provider_state"))))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Hóa đơn đã thay đổi, cần đối soát");
            return reserved;
        });
        long orderCode = ((Number) order.get("order_code")).longValue();
        long amount = ((Number) order.get("amount_vnd")).longValue();
        JsonNode data;
        try {
            try {
                data = read(orderCode);
            } catch (HttpClientErrorException.NotFound absent) {
                var body = new TreeMap<String, Object>();
                body.put("amount", amount);
                body.put("cancelUrl", properties.getPayosCancelUrl());
                body.put("description", Long.toString(orderCode));
                body.put("orderCode", orderCode);
                body.put("returnUrl", properties.getPayosReturnUrl());
                body.put("signature", sign(body, properties.getPayosChecksumKey()));
                data = verified(client.post()
                        .uri("/v2/payment-requests")
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class));
            }
            validateRemote(data, orderCode, amount, true);
        } catch (RuntimeException failure) {
            unknown(orderCode);
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Chưa rõ kết quả PayOS. Kiểm tra lại sẽ dùng cùng mã đơn, không tạo lệnh thu mới.");
        }
        String state = data.path("status").asText("PENDING");
        if (!Set.of("PENDING", "PROCESSING").contains(state)) {
            reconcileOrder(order);
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Phiên PayOS đã kết thúc. Kiểm tra kết quả đối soát.");
        }
        String link = data.path("paymentLinkId").asText(data.path("id").asText());
        String url = data.path("checkoutUrl").asText();
        if (url.isBlank() && !link.isBlank()) url = "https://pay.payos.vn/web/" + link;
        try {
            var uri = URI.create(url);
            if (!"https".equals(uri.getScheme())
                    || !"pay.payos.vn".equals(uri.getHost())
                    || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException invalid) {
            unknown(orderCode);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Đường dẫn PayOS không hợp lệ");
        }
        queries.updatePayosOrders(link, state, orderCode);
        return Map.of(
                "provider", "PAYOS", "mode", "LIVE", "transactionCode", code, "amountVnd", amount, "checkoutUrl", url);
    }

    @FinancialOperation("PAYOS_WEBHOOK")
    public void webhook(JsonNode payload) {
        configured();
        JsonNode data = payload.path("data");
        verify(data, payload.path("signature").asText());
        if (!payload.path("success").asBoolean()
                || !"00".equals(payload.path("code").asText())
                || !"00".equals(data.path("code").asText())) return;
        if (!"VND".equals(data.path("currency").asText())
                || !positiveInteger(data.path("amount"))
                || !positiveInteger(data.path("orderCode"))
                || data.path("reference").asText().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dữ liệu thanh toán không hợp lệ");
        long orderCode = data.path("orderCode").asLong();
        var orders = queries.findPayosOrdersForWebhook(orderCode);
        if (orders.isEmpty()) return; // Signed provider probes never create an invoice.
        var order = orders.get(0);
        long amount = ((Number) order.get("amount_vnd")).longValue();
        JsonNode remote;
        try {
            remote = read(orderCode);
            validateRemote(remote, orderCode, amount);
        } catch (RuntimeException failure) {
            unknown(orderCode);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "PayOS cần được kiểm tra lại");
        }
        if (!"PAID".equals(remote.path("status").asText())
                || remote.path("amountPaid").asLong() != amount
                || data.path("amount").asLong() > amount
                || !Objects.equals(
                        remote.path("id").asText(), data.path("paymentLinkId").asText())) {
            review(orderCode, "Webhook and provider totals or link do not agree");
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Giao dịch chưa đối soát đủ tiền");
        }
        applyRemote(order, remote, data.path("reference").asText());
    }

    /** Explicit reconciliation only queries a previously reserved order. It never creates one. */
    public Map<String, Object> reconcile(String code, String actor, String scope) {
        configured();
        var order = independent.execute(status -> {
            var tx = payments.findByTransactionCode(code)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            access.requireCustomer(tx.getCustomerId(), actor, scope);
            var rows = queries.findPayosOrdersForReconcile(code);
            if (rows.isEmpty())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Chưa có lệnh PayOS để đối soát");
            return rows.get(0);
        });
        reconcileOrder(order);
        return Map.of(
                "transactionCode", code, "message", "Đã kiểm tra phía máy chủ. Tải lại tiến trình để xem kết quả.");
    }

    void reconcileOrder(Map<String, Object> order) {
        configured();
        long orderCode = ((Number) order.get("order_code")).longValue();
        long amount = ((Number) order.get("amount_vnd")).longValue();
        JsonNode remote;
        try {
            remote = read(orderCode);
            validateRemote(remote, orderCode, amount);
        } catch (RuntimeException failure) {
            unknown(orderCode);
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Chưa rõ kết quả PayOS, sẽ kiểm tra lại cùng mã đơn");
        }
        String reference = "PAYOS-ORDER-" + orderCode;
        var transfers = remote.path("transactions");
        if (transfers.isArray() && !transfers.isEmpty())
            reference = transfers.get(transfers.size() - 1).path("reference").asText(reference);
        applyRemote(order, remote, reference);
    }

    private void applyRemote(Map<String, Object> order, JsonNode remote, String reference) {
        long orderCode = ((Number) order.get("order_code")).longValue();
        long amount = ((Number) order.get("amount_vnd")).longValue();
        String state = remote.path("status").asText();
        String reservedLink = Objects.toString(order.get("payment_link_id"), "");
        if (!reservedLink.isBlank() && !reservedLink.equals(remote.path("id").asText())) {
            review(orderCode, "Provider link differs from reserved link");
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã phiên PayOS không khớp");
        }
        long paid = remote.path("amountPaid").asLong();
        // Preserve the provider observation even if invoice/evidence processing then rolls back.
        queries.updatePayosOrdersForApplyRemote(state, paid, reference, orderCode);
        if (!"PAID".equals(state) || paid != amount) {
            if (paid == 0 && Set.of("CANCELLED", "EXPIRED").contains(state)) {
                int closed = queries.applySettledPayment(orderCode);
                if (closed == 0)
                    review(orderCode, "Provider ended without funds; admin may cancel after fresh reconciliation");
            } else if (paid > 0) review(orderCode, "Provider paid amount requires manual reconciliation");
            return;
        }
        try {
            transaction.executeWithoutResult(status -> {
                var tx = payments.findByTransactionCode(
                                order.get("transaction_code").toString())
                        .orElseThrow();
                if (workflow != null) workflow.reference(tx.getTransactionCode());
                if (Set.of("PAID", "REFUNDED").contains(tx.getPaymentStatus())) {
                    if (!"VERIFIED_PAYOS_WEBHOOK".equals(tx.getConfirmationSource())
                            && !"VERIFIED_PAYOS_RECONCILE".equals(tx.getConfirmationSource())
                            && !"VERIFIED_PAYOS_LATE".equals(tx.getConfirmationSource()))
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Khoản thu đã có nguồn đối soát khác");
                    if (workflow != null) workflow.duplicate();
                } else {
                    boolean late = "CANCELLED".equals(tx.getPaymentStatus());
                    if (Boolean.TRUE.equals(tx.getIsDeleted())
                            || (!"PENDING".equals(tx.getPaymentStatus()) && !late)
                            || tx.getTotalAmountVnd() != amount
                            || !"VND".equals(tx.getCurrency()))
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Trạng thái hóa đơn cần đối soát");
                    if (!late) reviews.requireApproved(tx.getShipmentCode(), tx.getCustomerId());
                    String previous = tx.getPaymentStatus();
                    if (workflow != null) workflow.transition(tx.getTransactionCode(), previous, "PAID");
                    tx.setPaymentStatus("PAID");
                    tx.setGatewayProvider("PAYOS");
                    tx.setGatewayReference(reference);
                    tx.setPaidAt(Instant.now());
                    tx.setConfirmationSource(late ? "VERIFIED_PAYOS_LATE" : "VERIFIED_PAYOS_RECONCILE");
                    String email = queries.findCompanies(tx.getCustomerId());
                    if (email == null || email.isBlank())
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Thiếu email doanh nghiệp đã xác minh");
                    tx.setReceiptEmail(email);
                    payments.saveAndFlush(tx);
                    queries.insertPaymentAuditLogs(UUID.randomUUID(), tx.getTransactionCode(), previous, reference);
                    evidence.capture(tx);
                }
                if ("VERIFIED_PAYOS_LATE".equals(tx.getConfirmationSource()) && "PAID".equals(tx.getPaymentStatus()))
                    review(
                            orderCode,
                            "Late verified funds after invoice cancellation; manual refund or review required");
                else queries.cancelPendingPayment(orderCode);
            });
        } catch (RuntimeException failure) {
            review(orderCode, "Provider verified funds but invoice processing needs review");
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Đã xác minh tiền tại PayOS; hồ sơ cần ADMIN đối soát, không thanh toán lại");
        }
    }

    private void unknown(long orderCode) {
        queries.updatePayosOrdersForUnknown(orderCode);
    }

    private void review(long orderCode, String note) {
        queries.updatePayosOrdersForReview(note, orderCode);
    }

    private static boolean positiveInteger(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToLong() && value.longValue() > 0;
    }

    private static void validateRemote(JsonNode data, long code, long amount) {
        validateRemote(data, code, amount, false);
    }

    private static void validateRemote(JsonNode data, long code, long amount, boolean checkout) {
        if (!positiveInteger(data.path("orderCode"))
                || data.path("orderCode").asLong() != code
                || !positiveInteger(data.path("amount"))
                || data.path("amount").asLong() != amount
                || !Set.of("PENDING", "PROCESSING", "PAID", "CANCELLED", "EXPIRED")
                        .contains(data.path("status").asText())
                || (!(checkout
                                && data.path("amountPaid").isMissingNode()
                                && "PENDING".equals(data.path("status").asText()))
                        && (!data.path("amountPaid").isIntegralNumber()
                                || !data.path("amountPaid").canConvertToLong()
                                || data.path("amountPaid").longValue() < 0))
                || data.path("id").asText(data.path("paymentLinkId").asText()).isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Dữ liệu PayOS không khớp lệnh đã lưu");
    }

    private void requireContractPrice(PaymentTransaction tx) {
        Integer count = queries.countB2bContracts(tx.getShipmentCode(), tx.getCustomerId(), tx.getBaseFreightVnd());
        if (count == null || count == 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cước phải khớp hợp đồng đã được duyệt");
    }

    private JsonNode read(long code) {
        JsonNode response =
                client.get().uri("/v2/payment-requests/{code}", code).retrieve().body(JsonNode.class);
        if (response == null || !"00".equals(response.path("code").asText()))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Không đọc được trạng thái PayOS");
        return response.path("data");
    }

    private JsonNode verified(JsonNode response) {
        if (response == null || !"00".equals(response.path("code").asText()))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "PayOS chưa tạo phiên");
        verify(response.path("data"), response.path("signature").asText());
        return response.path("data");
    }

    private void verify(JsonNode data, String signature) {
        var values = new TreeMap<String, Object>();
        if (!data.isObject()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        data.fields().forEachRemaining(e -> {
            if (e.getValue().isContainerNode()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            values.put(e.getKey(), e.getValue().isNull() ? "" : e.getValue().asText());
        });
        String expected = sign(values, properties.getPayosChecksumKey());
        if (signature.length() != 64
                || !MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.US_ASCII), signature.getBytes(StandardCharsets.US_ASCII)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chữ ký PayOS không hợp lệ");
    }

    static String sign(Map<String, ?> values, String key) {
        String data = new TreeMap<>(values)
                .entrySet().stream()
                        .map(e -> e.getKey() + "=" + (e.getValue() == null ? "" : e.getValue()))
                        .collect(Collectors.joining("&"));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot sign PayOS data", e);
        }
    }

    private void configured() {
        if (properties.getPayosClientId().isBlank()
                || properties.getPayosApiKey().isBlank()
                || properties.getPayosChecksumKey().isBlank()
                || properties.getPayosReturnUrl().isBlank()
                || properties.getPayosCancelUrl().isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS chưa cấu hình đầy đủ");
    }
}
