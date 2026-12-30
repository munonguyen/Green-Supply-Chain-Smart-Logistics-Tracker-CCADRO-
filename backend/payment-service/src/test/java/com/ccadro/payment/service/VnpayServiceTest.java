package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.repository.PaymentTransactionRepository;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class VnpayServiceTest {
  final PaymentTransactionRepository payments = mock(PaymentTransactionRepository.class);
  final ContractReviewService reviews = mock(ContractReviewService.class);
  final PaymentEvidenceService evidence = mock(PaymentEvidenceService.class);
  final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  final PaymentProperties properties = new PaymentProperties();
  final PaymentTransaction tx =
      PaymentTransaction.builder()
          .transactionCode("PAY-TEST")
          .shipmentCode("SHP-TEST")
          .customerId("BUYER")
          .baseFreightVnd(100000L)
          .totalAmountVnd(108000L)
          .build();
  VnpayService service;

  @BeforeEach
  void setup() {
    properties.setVnpayTmnCode("TEST1234");
    properties.setVnpayHashSecret("independent-test-secret");
    var manager = mock(PlatformTransactionManager.class);
    when(manager.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
    service =
        new VnpayService(
            properties,
            payments,
            mock(FinancialActorAccess.class),
            reviews,
            evidence,
            jdbc,
            manager);
  }

  Map<String, String> params() {
    return new HashMap<>(
        Map.of(
            "vnp_Amount",
            "10800000",
            "vnp_BankCode",
            "NCB",
            "vnp_OrderInfo",
            "Thanh toan van tai A+B",
            "vnp_ResponseCode",
            "00",
            "vnp_TmnCode",
            "TEST1234",
            "vnp_TransactionNo",
            "147852369",
            "vnp_TransactionStatus",
            "00",
            "vnp_TxnRef",
            "PAY-TEST"));
  }

  Map<String, String> signed(Map<String, String> p) {
    p.put("vnp_SecureHash", VnpayProtocol.sign(p, properties.getVnpayHashSecret()));
    return p;
  }

  void invoice() {
    when(payments.findByTransactionCode("PAY-TEST")).thenReturn(Optional.of(tx));
    when(jdbc.queryForList(contains("FROM vnpay_orders"), eq("PAY-TEST")))
        .thenReturn(List.of(Map.of("amount_vnd", 108000L)));
    when(jdbc.queryForObject(
            contains("FROM b2b_contracts"), eq(Integer.class), any(), any(), any()))
        .thenReturn(1);
    when(jdbc.queryForObject(contains("company_email"), eq(String.class), eq("BUYER")))
        .thenReturn("qa@example.invalid");
  }

  @Test
  void canonicalSignatureMatchesIndependentPythonHmacFixture() {
    assertEquals(
        "fefce6fa8c9f468bd1ced16874c19208fd9c11b056af4f71a06142bc417dffab4407a41d6c9aa9a7125d60239bf15ca29978769061118c2bc498766d30b0d094",
        VnpayProtocol.sign(params(), "independent-test-secret"));
    assertTrue(VnpayProtocol.canonical(params()).contains("A%2BB"));
  }

  @Test
  void nativeIpnSettlesOnceAndDuplicateDoesNotReemitEvidence() {
    invoice();
    var p = signed(params());
    assertEquals("00", service.ipn(p).get("RspCode"));
    assertEquals("PAID", tx.getPaymentStatus());
    assertEquals("VERIFIED_VNPAY_IPN", tx.getConfirmationSource());
    assertEquals("02", service.ipn(p).get("RspCode"));
    verify(evidence, times(1)).capture(tx);
  }

  @Test
  void invalidSignaturesAndWrongMerchantCannotReachInvoiceOrOutbox() {
    var p = signed(params());
    p.put("vnp_Amount", "1");
    assertEquals("97", service.ipn(p).get("RspCode"));
    p = params();
    p.put("vnp_TmnCode", "OTHER");
    assertEquals("97", service.ipn(signed(p)).get("RspCode"));
    verifyNoInteractions(payments, evidence, jdbc);
  }

  @Test
  void signedWrongAmountOrCurrencyAndDeclinedAttemptCannotPay() {
    invoice();
    var p = params();
    p.put("vnp_Amount", "10800001");
    assertEquals("04", service.ipn(signed(p)).get("RspCode"));
    p = params();
    p.put("vnp_CurrCode", "USD");
    assertEquals("04", service.ipn(signed(p)).get("RspCode"));
    p = params();
    p.put("vnp_TransactionStatus", "02");
    assertEquals("00", service.ipn(signed(p)).get("RspCode"));
    assertEquals("PENDING", tx.getPaymentStatus());
    verifyNoInteractions(evidence);
    verify(payments, never()).saveAndFlush(any());
  }

  @Test
  void checkoutBindsTheReservedAmountReturnUrlAndClientIpWithoutSettling() {
    invoice();
    properties.setVnpayReturnUrl("https://portal.example.invalid/customer");
    when(jdbc.queryForObject(contains("SELECT amount_vnd"), eq(Long.class), eq("PAY-TEST")))
        .thenReturn(108000L);
    var checkout = service.checkout("PAY-TEST", "buyer", "ROLE_CUSTOMER", "203.0.113.8");
    var uri = java.net.URI.create(checkout.get("checkoutUrl").toString());
    var fields = new HashMap<String, String>();
    for (String parameter : uri.getRawQuery().split("&")) {
      String[] pair = parameter.split("=", 2);
      fields.put(
          java.net.URLDecoder.decode(pair[0], java.nio.charset.StandardCharsets.UTF_8),
          java.net.URLDecoder.decode(pair[1], java.nio.charset.StandardCharsets.UTF_8));
    }
    assertEquals("10800000", fields.get("vnp_Amount"));
    assertEquals("203.0.113.8", fields.get("vnp_IpAddr"));
    assertEquals("https://portal.example.invalid/customer", fields.get("vnp_ReturnUrl"));
    assertTrue(fields.containsKey("vnp_ExpireDate"));
    assertTrue(VnpayProtocol.verified(fields, properties.getVnpayHashSecret()));
    assertEquals("PENDING", tx.getPaymentStatus());
    verifyNoInteractions(evidence);
  }

  @Test
  void missingProviderConfigurationCannotReturnAFakeCheckout() {
    properties.setVnpayHashSecret("");
    var error =
        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.checkout("PAY-TEST", "buyer", "ROLE_CUSTOMER", "203.0.113.8"));
    assertEquals(503, error.getStatusCode().value());
    verifyNoInteractions(payments, jdbc, evidence);
  }
}
