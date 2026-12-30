package com.ccadro.payment.service;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.repository.PaymentTransactionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PayosService {
  private final PaymentProperties properties;
  private final PaymentTransactionRepository payments;
  private final ContractReviewService reviews;
  private final FinancialActorAccess access;
  private final PaymentEvidenceService evidence;
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaction;
  private final TransactionTemplate independent;
  private final RestClient client;
  @org.springframework.beans.factory.annotation.Autowired(required=false) private com.ccadro.payment.observability.FinancialWorkflow workflow;

  @org.springframework.beans.factory.annotation.Autowired
  public PayosService(
      PaymentProperties properties,
      PaymentTransactionRepository payments,
      ContractReviewService reviews,
      FinancialActorAccess access,
      PaymentEvidenceService evidence,
      JdbcTemplate jdbc,
      PlatformTransactionManager manager,
      RestClient.Builder builder) {
    this(
        properties,
        payments,
        reviews,
        access,
        evidence,
        jdbc,
        manager,
        createClient(properties, builder));
  }

  PayosService(
      PaymentProperties properties,
      PaymentTransactionRepository payments,
      ContractReviewService reviews,
      FinancialActorAccess access,
      PaymentEvidenceService evidence,
      JdbcTemplate jdbc,
      PlatformTransactionManager manager,
      RestClient client) {
    this.properties = properties;
    this.payments = payments;
    this.reviews = reviews;
    this.access = access;
    this.evidence = evidence;
    this.jdbc = jdbc;
    transaction = new TransactionTemplate(manager);
    independent = new TransactionTemplate(manager);
    independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.client = client;
  }

  private static RestClient createClient(PaymentProperties properties, RestClient.Builder builder) {
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(3000);
    factory.setReadTimeout(10000);
    return builder
        .baseUrl(properties.getPayosBaseUrl())
        .requestFactory(factory)
        .defaultHeader("x-client-id", properties.getPayosClientId())
        .defaultHeader("x-api-key", properties.getPayosApiKey())
        .build();
  }

  @com.ccadro.payment.observability.FinancialOperation("PAYOS_CHECKOUT")
  public Map<String, Object> checkout(String code, String actor, String scope) {
    configured();
    // The invoice lock covers validation and durable order reservation together. Settlement
    // uses the same lock, so it cannot reprice an invoice between these two operations.
    Map<String, Object> order =
        independent.execute(
            status -> {
              var tx =
                  payments
                      .findByTransactionCode(code)
                      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
              access.requireCustomer(tx.getCustomerId(), actor, scope);
              if (Boolean.TRUE.equals(tx.getIsDeleted())
                  || !"PENDING".equals(tx.getPaymentStatus()))
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Chỉ thanh toán hóa đơn đang chờ");
              reviews.requireApproved(tx.getShipmentCode(), tx.getCustomerId());
              requireContractPrice(tx);
              Integer vnpay = jdbc.queryForObject("SELECT COUNT(*) FROM vnpay_orders WHERE transaction_code=?", Integer.class, code);
              if (vnpay != null && vnpay > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Hóa đơn đã mở phiên VNPay; cần tiếp tục cùng cổng");
              jdbc.update(
                  "INSERT INTO payos_orders (transaction_code, amount_vnd, shipment_code, customer_id) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE transaction_code=payos_orders.transaction_code",
                  code,
                  tx.getTotalAmountVnd(),
                  tx.getShipmentCode(),
                  tx.getCustomerId());
              var existing =
                  jdbc.queryForList(
                      "SELECT * FROM payos_orders WHERE customer_id=? AND shipment_code=?",
                      tx.getCustomerId(),
                      tx.getShipmentCode());
              if (existing.isEmpty() || !code.equals(existing.get(0).get("transaction_code")))
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Vận đơn đã có hóa đơn PayOS. Mở hóa đơn hiện có để tiếp tục.");
              var reserved = existing.get(0);
              if (((Number) reserved.get("amount_vnd")).longValue() != tx.getTotalAmountVnd())
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Hóa đơn đã thay đổi, cần đối soát");
              return reserved;
            });
    long orderCode = ((Number) order.get("order_code")).longValue();
    long amount = ((Number) order.get("amount_vnd")).longValue();
    JsonNode data;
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
      try {
        data =
            verified(
                client
                    .post()
                    .uri("/v2/payment-requests")
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class));
      } catch (Exception e) {
        throw new ResponseStatusException(
            HttpStatus.BAD_GATEWAY, "Chưa lấy được phiên PayOS. Thử lại sẽ dùng cùng mã đơn.");
      }
    }
    if (data.path("orderCode").asLong() != orderCode || data.path("amount").asLong() != amount)
      throw new ResponseStatusException(
          HttpStatus.BAD_GATEWAY, "PayOS trả dữ liệu không khớp hóa đơn");
    String url = data.path("checkoutUrl").asText();
    // GET payment information does not include checkoutUrl. The link ID is the stable public
    // checkout identifier.
    String link = data.path("paymentLinkId").asText(data.path("id").asText());
    if (url.isBlank() && !link.isBlank()) url = "https://pay.payos.vn/web/" + link;
    java.net.URI uri = java.net.URI.create(url);
    if (!"https".equals(uri.getScheme()) || !"pay.payos.vn".equals(uri.getHost()))
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Đường dẫn PayOS không hợp lệ");
    if (!Set.of("PENDING", "PROCESSING").contains(data.path("status").asText("PENDING")))
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Phiên PayOS đã kết thúc, cần kiểm tra trạng thái");
    jdbc.update("UPDATE payos_orders SET payment_link_id=? WHERE order_code=?", link, orderCode);
    return Map.of(
        "provider",
        "PAYOS",
        "mode",
        "LIVE",
        "transactionCode",
        code,
        "amountVnd",
        amount,
        "checkoutUrl",
        url);
  }

  @com.ccadro.payment.observability.FinancialOperation("PAYOS_WEBHOOK")
  public void webhook(JsonNode payload) {
    configured();
    JsonNode data = payload.path("data");
    verify(data, payload.path("signature").asText());
    if (!payload.path("success").asBoolean()
        || !"00".equals(payload.path("code").asText())
        || !"00".equals(data.path("code").asText())) return;
    if (!"VND".equals(data.path("currency").asText())
        || !data.path("amount").isIntegralNumber()
        || !data.path("amount").canConvertToLong()
        || data.path("amount").asLong() <= 0
        || !data.path("orderCode").isIntegralNumber()
        || !data.path("orderCode").canConvertToLong()
        || data.path("reference").asText().isBlank())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dữ liệu thanh toán không hợp lệ");
    long orderCode = data.path("orderCode").asLong();
    var orders = jdbc.queryForList("SELECT * FROM payos_orders WHERE order_code=?", orderCode);
    if (orders.isEmpty()) return; // Provider registration probes must never create a payment.
    var order = orders.get(0);
    JsonNode remote = read(orderCode);
    long amount = ((Number) order.get("amount_vnd")).longValue();
    if (!"PAID".equals(remote.path("status").asText())
        || remote.path("amountPaid").asLong() != amount
        || remote.path("amount").asLong() != amount
        || data.path("amount").asLong() > amount
        || !Objects.equals(remote.path("id").asText(), data.path("paymentLinkId").asText()))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Giao dịch chưa đối soát đủ tiền");
    transaction.executeWithoutResult(
        status -> {
          var tx =
              payments
                  .findByTransactionCode(order.get("transaction_code").toString())
                  .orElseThrow();
          if(workflow!=null)workflow.reference(tx.getTransactionCode());
          if ("PAID".equals(tx.getPaymentStatus())) {if(workflow!=null)workflow.duplicate();return;}
          if (Boolean.TRUE.equals(tx.getIsDeleted())
              || !"PENDING".equals(tx.getPaymentStatus())
              || tx.getTotalAmountVnd() != amount)
            throw new ResponseStatusException(
                HttpStatus.CONFLICT, "Trạng thái hóa đơn cần đối soát");
          reviews.requireApproved(tx.getShipmentCode(), tx.getCustomerId());
          requireContractPrice(tx);
          jdbc.update("INSERT INTO payment_gateway_receipts(provider,provider_reference,transaction_code,amount_vnd) VALUES('PAYOS',?,?,?)",
              data.path("reference").asText(), tx.getTransactionCode(), amount);
          if(workflow!=null)workflow.transition(tx.getTransactionCode(),tx.getPaymentStatus(),"PAID");
          tx.setPaymentStatus("PAID");
          tx.setGatewayProvider("PAYOS");
          tx.setGatewayReference(data.path("reference").asText());
          tx.setPaidAt(java.time.Instant.now());
          tx.setConfirmationSource("VERIFIED_PAYOS_WEBHOOK");
          String email =
              jdbc.queryForObject(
                  "SELECT company_email FROM companies WHERE company_code=? AND"
                      + " kyc_status='VERIFIED' AND is_deleted=false",
                  String.class,
                  tx.getCustomerId());
          if (email == null || email.isBlank())
            throw new ResponseStatusException(
                HttpStatus.CONFLICT, "Thiếu email doanh nghiệp đã xác minh");
          tx.setReceiptEmail(email);
          payments.saveAndFlush(tx);
          jdbc.update(
              "INSERT INTO"
                  + " payment_audit_logs(id,transaction_code,event_type,previous_status,new_status,actor,detail)"
                  + " VALUES (?,?,'PAYOS_CONFIRMED','PENDING','PAID','PAYOS',?)",
              UUID.randomUUID(),
              tx.getTransactionCode(),
              data.path("reference").asText());
          evidence.capture(tx);
        });
  }

  private void requireContractPrice(PaymentTransaction tx) {
    Integer count =
        jdbc.queryForObject(
            """
            SELECT count(*)
            FROM b2b_contracts c
            JOIN contract_review r ON r.contract_number=c.contract_number
            WHERE c.shipment_code=?
              AND c.customer_id=?
              AND c.is_deleted=FALSE
              AND r.status='APPROVED'
              AND c.contract_value_vnd=?
            """,
            Integer.class,
            tx.getShipmentCode(),
            tx.getCustomerId(),
            tx.getBaseFreightVnd());
    if (count == null || count == 0)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Cước phải khớp hợp đồng đã được duyệt");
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
    data.fields()
        .forEachRemaining(
            e -> {
              if (e.getValue().isContainerNode())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
              values.put(e.getKey(), e.getValue().isNull() ? "" : e.getValue().asText());
            });
    String expected = sign(values, properties.getPayosChecksumKey());
    if (signature.length() != 64
        || !MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.US_ASCII),
            signature.getBytes(StandardCharsets.US_ASCII)))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chữ ký PayOS không hợp lệ");
  }

  static String sign(Map<String, ?> values, String key) {
    String data =
        new TreeMap<>(values)
            .entrySet().stream()
                .map(e -> e.getKey() + "=" + (e.getValue() == null ? "" : e.getValue()))
                .collect(java.util.stream.Collectors.joining("&"));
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
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "PayOS chưa cấu hình đầy đủ");
  }
}
