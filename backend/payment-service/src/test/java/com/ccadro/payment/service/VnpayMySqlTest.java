package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.payment.configuration.*;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*(?:_ci|warehouse_fix_).*")
@SpringJUnitConfig(VnpayMySqlTest.Config.class)
class VnpayMySqlTest {
  @Configuration
  @EnableAutoConfiguration
  @EntityScan(basePackageClasses = PaymentTransaction.class)
  @EnableJpaRepositories(
      basePackageClasses = PaymentTransactionRepository.class,
      excludeFilters =
          @ComponentScan.Filter(
              type = FilterType.REGEX,
              pattern =
                  "^(?!.*(?:PaymentTransaction|PaymentAuditLog|B2bContract|ContractSlaEvent)Repository$).*"))
  static class Config {
    @Bean
    InvoicePreparation invoicePreparation(JdbcTemplate jdbc, ContractReviewService reviews) {
      return new InvoicePreparation(jdbc, reviews);
    }

    @Bean
    PaymentProperties properties() {
      var p = new PaymentProperties();
      p.setVnpayTmnCode("TEST1234");
      p.setVnpayHashSecret("native-integration-test-secret");
      return p;
    }

    @Bean
    ContractReviewService reviews() {
      return mock(ContractReviewService.class);
    }

    @Bean
    FinancialActorAccess access(JdbcTemplate jdbc) {
      return new FinancialActorAccess(jdbc);
    }

    @Bean
    EvidenceProperties evidenceProperties() {
      return new EvidenceProperties();
    }

    @Bean
    PaymentOutboxService outbox(JdbcTemplate jdbc, ObjectMapper json, EvidenceProperties p) {
      return new PaymentOutboxService(jdbc, json, p);
    }

    @Bean
    PaymentEvidenceService evidence(
        JdbcTemplate jdbc,
        ObjectMapper json,
        B2bContractRepository contracts,
        ContractSlaEventRepository sla,
        EvidenceProperties p,
        PaymentOutboxService outbox) {
      return spy(new PaymentEvidenceService(jdbc, json, contracts, sla, p, outbox));
    }

    @Bean
    PaymentService invoiceService(
        PaymentTransactionRepository payments,
        PaymentAuditLogRepository audits,
        B2bContractRepository contracts,
        PaymentProperties p,
        PaymentEvidenceService evidence,
        InvoicePreparation preparation) {
      return new PaymentService(
          new com.ccadro.payment.mapper.PaymentMapperImpl(),
          payments,
          audits,
          contracts,
          p,
          evidence,
          new com.ccadro.payment.validate.FinancialGovernanceValidator(),
          preparation);
    }

    @Bean
    VnpayService vnpay(
        PaymentProperties p,
        PaymentTransactionRepository payments,
        FinancialActorAccess access,
        ContractReviewService reviews,
        PaymentEvidenceService evidence,
        JdbcTemplate jdbc,
        PlatformTransactionManager manager) {
      return new VnpayService(p, payments, access, reviews, evidence, jdbc, manager);
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    r.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    r.add("spring.datasource.url", () -> System.getenv("MYSQL_TEST_URL"));
    r.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USER"));
    r.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
    r.add("spring.datasource.hikari.transaction-isolation", () -> "TRANSACTION_READ_COMMITTED");
    r.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    r.add("spring.jpa.properties.hibernate.type.preferred_uuid_jdbc_type", () -> "CHAR");
    r.add("spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type", () -> "TIMESTAMP");
    r.add("spring.jpa.properties.hibernate.jdbc.time_zone", () -> "UTC");
    r.add("eureka.client.enabled", () -> false);
  }

  @Autowired InvoicePreparation invoicePreparation;
  @Autowired PlatformTransactionManager manager;
  @Autowired PaymentService invoiceService;
  @Autowired VnpayService service;
  @Autowired JdbcTemplate jdbc;
  @Autowired PaymentEvidenceService evidence;
  String customer;

  @BeforeEach
  void setup() {
    reset(AopTestUtils.<PaymentEvidenceService>getUltimateTargetObject(evidence));
    customer = "Q-" + UUID.randomUUID();
    jdbc.update(
        "INSERT INTO companies(company_code,company_name,company_email,kyc_status)"
            + " VALUES(?,'Synthetic QA','qa@example.invalid','VERIFIED')",
        customer);
  }

  String invoice() throws Exception {
    String suffix = UUID.randomUUID().toString(),
        code = "P-" + suffix,
        shipment = "S-" + suffix,
        contract = "C-" + suffix;
    byte[] signed;
    try (var doc = new org.apache.pdfbox.pdmodel.PDDocument()) {
      doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
      var out = new java.io.ByteArrayOutputStream();
      doc.save(out);
      signed = out.toByteArray();
    }
    jdbc.update(
        "INSERT INTO"
            + " b2b_contracts(contract_number,shipment_code,customer_id,customer_name,contract_value_vnd,contract_status)"
            + " VALUES(?,?,?,'Synthetic QA',100000,'SIGNED_ACTIVE')",
        contract,
        shipment,
        customer);
    jdbc.update(
        "INSERT INTO"
            + " contract_review(contract_number,status,invited_by,recipient_email,document_snapshot,document_sha256,signed_pdf)"
            + " VALUES(?,'APPROVED','qa','qa@example.invalid',JSON_OBJECT('contractValueVnd',100000),?,?)",
        contract,
        "0".repeat(64),
        signed);
    jdbc.update(
        "INSERT INTO"
            + " payment_transactions(transaction_code,invoice_number,shipment_code,customer_id,payment_method,base_freight_vnd,total_amount_vnd,created_by_username)"
            + " VALUES(?,?,?,?,'VNPAY',100000,108000,'qa')",
        code,
        "I-" + suffix,
        shipment,
        customer);
    jdbc.update("INSERT INTO vnpay_orders(transaction_code,amount_vnd) VALUES(?,108000)", code);
    return code;
  }

  Map<String, String> ipn(String code, String reference) {
    var p =
        new HashMap<>(
            Map.of(
                "vnp_TmnCode",
                "TEST1234",
                "vnp_Amount",
                "10800000",
                "vnp_TxnRef",
                code,
                "vnp_ResponseCode",
                "00",
                "vnp_TransactionStatus",
                "00",
                "vnp_TransactionNo",
                reference));
    p.put("vnp_SecureHash", VnpayProtocol.sign(p, "native-integration-test-secret"));
    return p;
  }

  int count(String table, String code) {
    return jdbc.queryForObject(
        "SELECT COUNT(*) FROM " + table + " WHERE transaction_code=?", Integer.class, code);
  }

  String state(String code) {
    return jdbc.queryForObject(
        "SELECT payment_status FROM payment_transactions WHERE transaction_code=?",
        String.class,
        code);
  }

  @Test
  void simultaneousIpnProducesOnePaymentEvidenceAndOneKafkaOutboxEvent() throws Exception {
    String code = invoice();
    var payload = ipn(code, Long.toString(Math.abs(UUID.randomUUID().getMostSignificantBits())));
    var pool = Executors.newFixedThreadPool(2);
    var gate = new CountDownLatch(1);
    try {
      Callable<String> work =
          () -> {
            gate.await();
            return service.ipn(payload).get("RspCode");
          };
      var first = pool.submit(work);
      var second = pool.submit(work);
      gate.countDown();
      assertEquals(
          Set.of("00", "02"),
          Set.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)));
      assertEquals("PAID", state(code));
      assertEquals(1, count("payment_gateway_receipts", code));
      assertEquals(1, count("payment_evidence", code));
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM outbox_event o JOIN payment_evidence e ON o.aggregate_id=e.id"
                  + " WHERE e.transaction_code=? AND o.event_type='PAYMENT_EVIDENCE_LEGAL_READY'",
              Integer.class,
              code));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void providerReferenceCannotSettleTwoInvoices() throws Exception {
    String first = invoice(),
        second = invoice(),
        reference = Long.toString(Math.abs(UUID.randomUUID().getMostSignificantBits()));
    assertEquals("00", service.ipn(ipn(first, reference)).get("RspCode"));
    assertEquals("99", service.ipn(ipn(second, reference)).get("RspCode"));
    assertEquals("PENDING", state(second));
    assertEquals(0, count("payment_evidence", second));
    assertEquals(0, count("payment_gateway_receipts", second));
  }

  @Test
  void evidenceFailureRollsBackPaymentReceiptAndAudit() throws Exception {
    String code = invoice();
    doThrow(new IllegalStateException("Synthetic archive failure"))
        .when(AopTestUtils.<PaymentEvidenceService>getUltimateTargetObject(evidence))
        .capture(any());
    assertThrows(IllegalStateException.class, () -> service.ipn(ipn(code, "1234567890")));
    assertEquals("PENDING", state(code));
    assertEquals(0, count("payment_gateway_receipts", code));
    assertEquals(0, count("payment_evidence", code));
    assertEquals(0, count("payment_audit_logs", code));
  }

  @Test
  void invoiceInputsComeFromOwnedShipmentAndFrozenContractInsteadOfBrowserClaims()
      throws Exception {
    String code = invoice();
    String shipment =
        jdbc.queryForObject(
            "SELECT shipment_code FROM payment_transactions WHERE transaction_code=?",
            String.class,
            code);
    jdbc.update(
        "INSERT INTO"
            + " shipment(shipment_code,customer_id,origin_name,origin_geom,destination_name,destination_geom,cargo_weight_tons)"
            + " VALUES(?,?,'Actual origin',ST_GeomFromText('POINT(106"
            + " 10)',4326,'axis-order=long-lat'),'Actual destination',ST_GeomFromText('POINT(106.1"
            + " 10.1)',4326,'axis-order=long-lat'),10)",
        shipment,
        customer);
    var request = new com.ccadro.payment.dto.request.CreatePaymentRequest();
    request.setShipmentCode(shipment);
    request.setCustomerId(customer);
    request.setBaseFreightVnd(100000L);
    request.setPowertrainType("EV");
    request.setCo2SavedKg(99999.0);
    request.setReceiptEmail("unverified@example.invalid");
    var tx = new org.springframework.transaction.support.TransactionTemplate(manager);
    tx.executeWithoutResult(status -> invoicePreparation.prepare(request));
    assertEquals("UNASSIGNED", request.getPowertrainType());
    assertNull(request.getCo2SavedKg());
    assertEquals("qa@example.invalid", request.getReceiptEmail());
    assertEquals("Actual origin", request.getOriginName());
    request.setCustomerId("ANOTHER-COMPANY");
    assertEquals(
        404,
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> tx.executeWithoutResult(status -> invoicePreparation.prepare(request)))
            .getStatusCode()
            .value());
    request.setCustomerId(customer);
    request.setBaseFreightVnd(1000L);
    assertEquals(
        409,
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> tx.executeWithoutResult(status -> invoicePreparation.prepare(request)))
            .getStatusCode()
            .value());
  }

  @Test
  void concurrentInvoiceCreationReusesTheExistingInvoiceAndIgnoresClientGreenClaims()
      throws Exception {
    String old = invoice();
    String shipment =
        jdbc.queryForObject(
            "SELECT shipment_code FROM payment_transactions WHERE transaction_code=?",
            String.class,
            old);
    jdbc.update("DELETE FROM vnpay_orders WHERE transaction_code=?", old);
    jdbc.update("DELETE FROM payment_transactions WHERE transaction_code=?", old);
    jdbc.update(
        "INSERT INTO"
            + " shipment(shipment_code,customer_id,origin_name,origin_geom,destination_name,destination_geom,cargo_weight_tons)"
            + " VALUES(?,?,'Origin',ST_GeomFromText('POINT(106"
            + " 10)',4326,'axis-order=long-lat'),'Destination',ST_GeomFromText('POINT(106.1"
            + " 10.1)',4326,'axis-order=long-lat'),10)",
        shipment,
        customer);
    var pool = Executors.newFixedThreadPool(2);
    var gate = new CountDownLatch(1);
    try {
      Callable<com.ccadro.payment.dto.response.PaymentTransactionResponse> create =
          () -> {
            gate.await();
            var request = new com.ccadro.payment.dto.request.CreatePaymentRequest();
            request.setShipmentCode(shipment);
            request.setCustomerId(customer);
            request.setBaseFreightVnd(100000L);
            request.setPaymentMethod("VNPAY_QR");
            request.setPowertrainType("EV");
            request.setCo2SavedKg(99999.0);
            request.setCreatedByUsername("qa");
            return invoiceService.createPayment(request);
          };
      var one = pool.submit(create);
      var two = pool.submit(create);
      gate.countDown();
      var first = one.get(20, TimeUnit.SECONDS);
      var second = two.get(20, TimeUnit.SECONDS);
      assertEquals(first.getTransactionCode(), second.getTransactionCode());
      assertEquals(108000L, first.getTotalAmountVnd());
      assertEquals(0L, first.getGreenEsgDiscountVnd());
      assertNull(first.getCo2SavedKg());
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM payment_transactions WHERE shipment_code=?",
              Integer.class,
              shipment));
    } finally {
      pool.shutdownNow();
    }
  }
}
