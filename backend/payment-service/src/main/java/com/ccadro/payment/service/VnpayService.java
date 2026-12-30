package com.ccadro.payment.service;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.repository.PaymentTransactionRepository;
import java.math.BigInteger;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VnpayService {
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private com.ccadro.payment.observability.FinancialWorkflow workflow;

  private final PaymentProperties properties;
  private final PaymentTransactionRepository payments;
  private final FinancialActorAccess access;
  private final ContractReviewService reviews;
  private final PaymentEvidenceService evidence;
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaction;

  public VnpayService(
      PaymentProperties properties,
      PaymentTransactionRepository payments,
      FinancialActorAccess access,
      ContractReviewService reviews,
      PaymentEvidenceService evidence,
      JdbcTemplate jdbc,
      PlatformTransactionManager manager) {
    this.properties = properties;
    this.payments = payments;
    this.access = access;
    this.reviews = reviews;
    this.evidence = evidence;
    this.jdbc = jdbc;
    this.transaction = new TransactionTemplate(manager);
  }

  @Transactional
  public Map<String, Object> checkout(String code, String actor, String scope, String ip) {
    configured();
    var tx =
        payments
            .findByTransactionCode(code)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    access.requireCustomer(tx.getCustomerId(), actor, scope);
    if (Boolean.TRUE.equals(tx.getIsDeleted())
        || !"PENDING".equals(tx.getPaymentStatus())
        || !"VND".equals(tx.getCurrency())
        || tx.getTotalAmountVnd() == null
        || tx.getTotalAmountVnd() <= 0)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Hóa đơn không còn chờ thanh toán VND");
    reviews.requireApproved(tx.getShipmentCode(), tx.getCustomerId());
    requireContractPrice(tx);
    if (payments.hasPayosOrder(code))
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Hóa đơn đã mở phiên PayOS; cần tiếp tục cùng cổng");
    jdbc.update(
        "INSERT INTO vnpay_orders(transaction_code,amount_vnd) VALUES(?,?) ON DUPLICATE KEY UPDATE"
            + " transaction_code=vnpay_orders.transaction_code",
        code,
        tx.getTotalAmountVnd());
    Long reserved =
        jdbc.queryForObject(
            "SELECT amount_vnd FROM vnpay_orders WHERE transaction_code=?", Long.class, code);
    if (!Objects.equals(reserved, tx.getTotalAmountVnd()))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Hóa đơn đã thay đổi, cần đối soát");
    var params = new TreeMap<String, String>();
    var format =
        DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    Instant now = Instant.now();
    params.put("vnp_Version", "2.1.0");
    params.put("vnp_Command", "pay");
    params.put("vnp_TmnCode", properties.getVnpayTmnCode());
    params.put(
        "vnp_Amount", BigInteger.valueOf(reserved).multiply(BigInteger.valueOf(100)).toString());
    params.put("vnp_CurrCode", "VND");
    params.put("vnp_TxnRef", code);
    params.put("vnp_OrderInfo", "Thanh toan hoa don " + code);
    params.put("vnp_OrderType", "other");
    params.put("vnp_Locale", "vn");
    params.put("vnp_ReturnUrl", properties.getVnpayReturnUrl());
    params.put("vnp_IpAddr", ip);
    params.put("vnp_CreateDate", format.format(now));
    params.put("vnp_ExpireDate", format.format(now.plusSeconds(900)));
    return Map.of(
        "provider",
        "VNPAY",
        "mode",
        "SIGNED_CHECKOUT",
        "transactionCode",
        code,
        "amountVnd",
        reserved,
        "checkoutUrl",
        properties.getVnpayPayUrl()
            + "?"
            + VnpayProtocol.canonical(params)
            + "&vnp_SecureHash="
            + VnpayProtocol.sign(params, properties.getVnpayHashSecret()));
  }

  /** Native IPN response, not an ApiResponse wrapper. Browser return URLs never settle invoices. */
  @com.ccadro.payment.observability.FinancialOperation("VNPAY_IPN")
  public Map<String, String> ipn(Map<String, String> params) {
    configured();
    if (!VnpayProtocol.verified(params, properties.getVnpayHashSecret())
        || !properties.getVnpayTmnCode().equals(params.get("vnp_TmnCode")))
      return reply("97", "Invalid signature");
    try {
      return transaction.execute(status -> settle(params));
    } catch (org.springframework.dao.DataIntegrityViolationException conflict) {
      // A receipt already attached to another invoice must roll the entire transaction back.
      return reply("99", "Receipt requires reconciliation");
    }
  }

  private Map<String, String> settle(Map<String, String> p) {
    var found = payments.findByTransactionCode(p.getOrDefault("vnp_TxnRef", ""));
    if (found.isEmpty() || Boolean.TRUE.equals(found.get().getIsDeleted()))
      return reply("01", "Order not found");
    var tx = found.get();
    if (workflow != null) workflow.reference(tx.getTransactionCode());
    var orders =
        jdbc.queryForList(
            "SELECT amount_vnd FROM vnpay_orders WHERE transaction_code=?",
            tx.getTransactionCode());
    if (orders.isEmpty()) return reply("01", "Order not found");
    String amount = p.getOrDefault("vnp_Amount", "");
    if (!amount.matches("[0-9]{1,22}")
        || !new BigInteger(amount)
            .equals(BigInteger.valueOf(tx.getTotalAmountVnd()).multiply(BigInteger.valueOf(100)))
        || ((Number) orders.get(0).get("amount_vnd")).longValue() != tx.getTotalAmountVnd()
        || !"VND".equals(tx.getCurrency())
        || !"VND".equals(p.getOrDefault("vnp_CurrCode", "VND")))
      return reply("04", "Invalid amount");
    if (!"PENDING".equals(tx.getPaymentStatus())) return reply("02", "Order already confirmed");
    if (!"00".equals(p.get("vnp_ResponseCode")) || !"00".equals(p.get("vnp_TransactionStatus"))) {
      if (workflow != null) workflow.rejected();
      return reply("00", "Failed attempt acknowledged");
    }
    String reference = p.getOrDefault("vnp_TransactionNo", "");
    if (!reference.matches("[0-9]{1,32}") || reference.matches("0+"))
      return reply("99", "Invalid transaction reference");
    reviews.requireApproved(tx.getShipmentCode(), tx.getCustomerId());
    requireContractPrice(tx);
    String email =
        jdbc.queryForObject(
            "SELECT company_email FROM companies WHERE company_code=? AND kyc_status='VERIFIED' AND"
                + " is_deleted=false",
            String.class,
            tx.getCustomerId());
    if (email == null || email.isBlank())
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Thiếu email doanh nghiệp đã xác minh");
    jdbc.update(
        "INSERT INTO"
            + " payment_gateway_receipts(provider,provider_reference,transaction_code,amount_vnd)"
            + " VALUES('VNPAY',?,?,?)",
        reference,
        tx.getTransactionCode(),
        tx.getTotalAmountVnd());
    if (workflow != null) workflow.transition(tx.getTransactionCode(), "PENDING", "PAID");
    tx.setPaymentMethod("VNPAY");
    tx.setPaymentStatus("PAID");
    tx.setGatewayProvider("VNPAY");
    tx.setGatewayReference(reference);
    tx.setPaidAt(Instant.now());
    tx.setConfirmationSource("VERIFIED_VNPAY_IPN");
    tx.setReceiptEmail(email);
    payments.saveAndFlush(tx);
    jdbc.update(
        "INSERT INTO"
            + " payment_audit_logs(id,transaction_code,event_type,previous_status,new_status,actor,detail)"
            + " VALUES(?,?,'VNPAY_CONFIRMED','PENDING','PAID','VNPAY',?)",
        UUID.randomUUID(),
        tx.getTransactionCode(),
        reference);
    evidence.capture(tx);
    return reply("00", "Confirm success");
  }

  private void requireContractPrice(PaymentTransaction tx) {
    Integer count =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM b2b_contracts c JOIN contract_review r ON"
                + " r.contract_number=c.contract_number WHERE c.shipment_code=? AND c.customer_id=?"
                + " AND NOT c.is_deleted AND r.status='APPROVED' AND c.contract_value_vnd=?",
            Integer.class,
            tx.getShipmentCode(),
            tx.getCustomerId(),
            tx.getBaseFreightVnd());
    if (count == null || count == 0)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Cước phải khớp hợp đồng được duyệt");
  }

  private void configured() {
    if (properties.getVnpayTmnCode().isBlank()
        || properties.getVnpayHashSecret().isBlank()
        || properties.getVnpayReturnUrl().isBlank())
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "VNPay chưa được cấu hình");
  }

  private Map<String, String> reply(String code, String message) {
    if (workflow != null) {
      if ("02".equals(code)) workflow.duplicate();
      else if (!"00".equals(code)) workflow.rejected();
    }
    return Map.of("RspCode", code, "Message", message);
  }
}
