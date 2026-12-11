package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.repository.PaymentTransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class PayosServiceTest {
  private final PaymentTransactionRepository payments = mock(PaymentTransactionRepository.class);
  private final ContractReviewService reviews = mock(ContractReviewService.class);
  private final FinancialActorAccess access = mock(FinancialActorAccess.class);
  private final PaymentEvidenceService evidence = mock(PaymentEvidenceService.class);
  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final ObjectMapper json = new ObjectMapper();
  private MockRestServiceServer server;
  private PayosService service;
  private PaymentTransaction tx;

  @BeforeEach
  void setup() {
    var properties = new PaymentProperties();
    properties.setPayosApiKey("test-api-key");
    properties.setPayosClientId("test-client");
    properties.setPayosChecksumKey("test-checksum");
    properties.setPayosReturnUrl("https://example.com/return");
    properties.setPayosCancelUrl("https://example.com/cancel");
    var manager = mock(PlatformTransactionManager.class);
    when(manager.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
    var builder = RestClient.builder().baseUrl("https://api-merchant.payos.vn")
        .messageConverters(converters -> {
          converters.removeIf(c -> c instanceof org.springframework.http.converter.json.JacksonJsonHttpMessageConverter);
          converters.add(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(json));
        });
    server = MockRestServiceServer.bindTo(builder).build();
    service =
        new PayosService(
            properties, payments, reviews, access, evidence, jdbc, manager, builder.build());
    tx =
        PaymentTransaction.builder()
            .transactionCode("PAY-TEST")
            .shipmentCode("SHP-TEST")
            .customerId("BUYER")
            .totalAmountVnd(1000L)
            .paymentStatus("PENDING")
            .build();
  }

  Map<String, Object> data(long amount) {
    return Map.of(
        "orderCode",
        100001,
        "amount",
        amount,
        "reference",
        "BANK-REF",
        "currency",
        "VND",
        "paymentLinkId",
        "link-id",
        "code",
        "00");
  }

  String payload(long amount) throws Exception {
    var data = data(amount);
    return json.writeValueAsString(
        Map.of(
            "success",
            true,
            "code",
            "00",
            "data",
            data,
            "signature",
            PayosService.sign(data, "test-checksum")));
  }

  void orderAndProvider() {
    when(jdbc.queryForList("SELECT * FROM payos_orders WHERE order_code=?", 100001L))
        .thenReturn(List.of(Map.of("transaction_code", "PAY-TEST", "amount_vnd", 1000L)));
    server
        .expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/100001"))
        .andRespond(
            withSuccess(
                "{\"code\":\"00\",\"data\":{\"id\":\"link-id\",\"status\":\"PAID\",\"amount\":1000,\"amountPaid\":1000}}",
                MediaType.APPLICATION_JSON));
  }

  @Test
  void repeatedVerifiedWebhookCapturesEvidenceOnce() throws Exception {
    orderAndProvider();
    server
        .expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/100001"))
        .andRespond(
            withSuccess(
                "{\"code\":\"00\",\"data\":{\"id\":\"link-id\",\"status\":\"PAID\",\"amount\":1000,\"amountPaid\":1000}}",
                MediaType.APPLICATION_JSON));
    when(payments.findByTransactionCode("PAY-TEST")).thenReturn(Optional.of(tx));
    when(jdbc.queryForObject(anyString(), eq(String.class), eq("BUYER")))
        .thenReturn("billing@example.com");
    service.webhook(json.readTree(payload(1000)));
    service.webhook(json.readTree(payload(1000)));
    assertEquals("PAID", tx.getPaymentStatus());
    assertEquals("VERIFIED_PAYOS_WEBHOOK", tx.getConfirmationSource());
    assertEquals("billing@example.com", tx.getReceiptEmail());
    verify(evidence, times(1)).capture(tx);
    verify(payments, times(1)).saveAndFlush(tx);
    server.verify();
  }

  @Test
  void mismatchedAmountNeverConfirms() throws Exception {
    when(jdbc.queryForList("SELECT * FROM payos_orders WHERE order_code=?", 100001L))
        .thenReturn(List.of(Map.of("transaction_code", "PAY-TEST", "amount_vnd", 1000L)));
    server
        .expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/100001"))
        .andRespond(
            withSuccess(
                "{\"code\":\"00\",\"data\":{\"id\":\"link-id\",\"status\":\"PENDING\",\"amount\":1000,\"amountPaid\":999}}",
                MediaType.APPLICATION_JSON));
    assertThrows(ResponseStatusException.class, () -> service.webhook(json.readTree(payload(999))));
    verifyNoInteractions(payments, evidence);
  }

  @Test
  void finalInstallmentConfirmsOnlyWhenProviderReportsFullTotal() throws Exception {
    orderAndProvider();
    when(payments.findByTransactionCode("PAY-TEST")).thenReturn(Optional.of(tx));
    when(jdbc.queryForObject(anyString(), eq(String.class), eq("BUYER")))
        .thenReturn("billing@example.com");
    service.webhook(json.readTree(payload(400)));
    assertEquals("PAID", tx.getPaymentStatus());
    verify(evidence).capture(tx);
  }

  @Test
  void invalidSignatureNeverContactsProviderOrLedger() throws Exception {
    var payload = json.readTree(payload(1000));
    ((com.fasterxml.jackson.databind.node.ObjectNode) payload).put("signature", "0".repeat(64));
    assertThrows(ResponseStatusException.class, () -> service.webhook(payload));
    verifyNoInteractions(payments, evidence, jdbc);
  }

  @Test
  void signedProviderProbeDoesNotCreatePayment() throws Exception {
    when(jdbc.queryForList("SELECT * FROM payos_orders WHERE order_code=?", 100001L))
        .thenReturn(List.of());
    service.webhook(json.readTree(payload(1000)));
    verifyNoInteractions(payments, evidence);
  }

  @Test
  void checkoutRejectsSmallerOrLargerProviderInvoice() {
    when(payments.findByTransactionCode("PAY-TEST")).thenReturn(Optional.of(tx));
    when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("SHP-TEST"), eq("BUYER"), isNull()))
        .thenReturn(1);
    when(jdbc.queryForList(
            "SELECT * FROM payos_orders WHERE customer_id=? AND shipment_code=?",
            "BUYER",
            "SHP-TEST"))
        .thenReturn(
            List.of(
                Map.of(
                    "order_code", 100001L, "transaction_code", "PAY-TEST", "amount_vnd", 1000L)));
    for (long amount : new long[] {999, 1001}) {
      server
          .expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/100001"))
          .andRespond(
              withSuccess(
                  "{\"code\":\"00\",\"data\":{\"orderCode\":100001,\"amount\":"
                      + amount
                      + ",\"id\":\"link-id\",\"status\":\"PENDING\"}}",
                  MediaType.APPLICATION_JSON));
      var error =
          assertThrows(
              ResponseStatusException.class,
              () -> service.checkout("PAY-TEST", "buyer", "ROLE_CUSTOMER"));
      assertEquals(502, error.getStatusCode().value());
      server.verify();
      server.reset();
    }
    verifyNoInteractions(evidence);
  }
}
