package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import java.util.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.dto.request.ConfirmPaymentRequest;
import com.ccadro.payment.repository.*;

@SpringJUnitConfig(PaymentTransactionSqlTest.Config.class)
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".+")
class PaymentTransactionSqlTest {
    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = PaymentTransactionRepository.class)
    static class Config {
        @Bean
        DriverManagerDataSource dataSource() {
            return new DriverManagerDataSource(
                    System.getenv("MYSQL_TEST_URL"),
                    System.getenv("MYSQL_TEST_USER"),
                    System.getenv("MYSQL_TEST_PASSWORD"));
        }

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(DriverManagerDataSource ds) {
            var bean = new LocalContainerEntityManagerFactoryBean();
            bean.setDataSource(ds);
            bean.setPackagesToScan("com.ccadro.payment.entity");
            bean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            bean.setJpaPropertyMap(Map.of(
                    "hibernate.hbm2ddl.auto",
                    "none",
                    "hibernate.type.preferred_uuid_jdbc_type",
                    "CHAR",
                    "hibernate.type.preferred_instant_jdbc_type",
                    "TIMESTAMP",
                    "hibernate.jdbc.time_zone",
                    "UTC"));
            return bean;
        }

        @Bean
        PlatformTransactionManager transactionManager(jakarta.persistence.EntityManagerFactory emf) {
            return new JpaTransactionManager(emf);
        }

        @Bean
        JdbcTemplate jdbc(DriverManagerDataSource ds) {
            return new JdbcTemplate(ds);
        }

        @Bean
        PaymentService payments(
                PaymentTransactionRepository repo, PaymentAuditLogRepository audit, B2bContractRepository contracts) {
            return new PaymentService(
                    org.mapstruct.factory.Mappers.getMapper(com.ccadro.payment.mapper.PaymentMapper.class),
                    repo,
                    audit,
                    contracts,
                    new PaymentProperties(),
                    mock(PaymentEvidenceService.class));
        }
    }

    @Autowired
    PaymentTransactionRepository repo;

    @Autowired
    PaymentService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager manager;

    final List<String> codes = new ArrayList<>();

    String invoice() {
        String code = "SQL-" + UUID.randomUUID().toString().replace("-", "");
        codes.add(code);
        jdbc.update(
                "INSERT INTO payment_transactions(id,transaction_code,invoice_number,shipment_code,customer_id,payment_method,base_freight_vnd,total_amount_vnd) VALUES(?,?,?,?,?,'VIETQR_NAPAS',1000,1080)",
                UUID.randomUUID().toString(),
                code,
                "INV-" + code,
                "SHP-" + code,
                code);
        return code;
    }

    @AfterEach
    void cleanup() {
        for (String code : codes) {
            jdbc.update("DELETE FROM payment_audit_logs WHERE transaction_code=?", code);
            jdbc.update("DELETE FROM payment_manual_receipts WHERE transaction_code=?", code);
            jdbc.update("DELETE FROM payos_orders WHERE transaction_code=?", code);
            jdbc.update("DELETE FROM payment_transactions WHERE transaction_code=?", code);
        }
    }

    @Test
    void nativeProviderExistenceWorksForAbsentAndPresentMysqlNumericResults() {
        String code = invoice();
        assertFalse(repo.hasPayosOrder(code));
        jdbc.update(
                "INSERT INTO payos_orders(transaction_code,shipment_code,customer_id,amount_vnd) VALUES(?,?,?,1080)",
                code,
                "SHP-" + code,
                code);
        assertTrue(repo.hasPayosOrder(code));
    }

    @Test
    void realJpaConfirmationCommitsOnceAndArchiveKeepsFinancialTotals() {
        String code = invoice();
        var proof = new ConfirmPaymentRequest();
        proof.setGatewayReference("BANK-" + code);
        proof.setPaidAmountVnd(1080L);
        assertEquals("PAID", service.confirmPayment(code, proof).getPaymentStatus());
        assertEquals("PAID", service.confirmPayment(code, proof).getPaymentStatus());
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT count(*) FROM payment_manual_receipts WHERE transaction_code=?", Integer.class, code));
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT count(*) FROM payment_audit_logs WHERE transaction_code=? AND event_type='CONFIRMED_PAID'",
                        Integer.class,
                        code));
        jdbc.update("UPDATE payment_transactions SET is_deleted=true WHERE transaction_code=?", code);
        assertEquals(1080, service.getSummary(code).getTotalPaidVnd());
    }

    @Test
    void duplicateBankReferenceRollsBackTheOtherInvoiceAndReservationRollbackIsRetryable() {
        String first = invoice(), second = invoice();
        var proof = new ConfirmPaymentRequest();
        proof.setGatewayReference("BANK-" + first);
        proof.setPaidAmountVnd(1080L);
        service.confirmPayment(first, proof);
        assertThrows(RuntimeException.class, () -> service.confirmPayment(second, proof));
        assertEquals(
                "PENDING",
                jdbc.queryForObject(
                        "SELECT payment_status FROM payment_transactions WHERE transaction_code=?",
                        String.class,
                        second));
        String retry = "RETRY-" + second;
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(manager).execute(status -> {
            repo.reserveManualReceipt(retry, second, 1080);
            throw new IllegalStateException("Synthetic rollback");
        }));
        new TransactionTemplate(manager).executeWithoutResult(status -> repo.reserveManualReceipt(retry, second, 1080));
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT count(*) FROM payment_manual_receipts WHERE bank_reference=?", Integer.class, retry));
    }

    @Test
    void refundReferenceCannotBeReusedAndFailedUpdateRollsBackTheSecondInvoice() {
        String first = invoice(), second = invoice();
        for (String code : List.of(first, second)) {
            var proof = new ConfirmPaymentRequest();
            proof.setGatewayReference("BANK-" + code);
            proof.setPaidAmountVnd(1080L);
            service.confirmPayment(code, proof);
        }
        var refund = new com.ccadro.payment.dto.request.RefundPaymentRequest();
        refund.setReason("Synthetic bank refund evidence");
        refund.setRefundReference("REFUND-" + first);
        refund.setRefundedAmountVnd(1080L);
        service.refundPayment(first, refund);
        service.refundPayment(first, refund);
        var failure = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.refundPayment(second, refund));
        assertEquals(409, failure.getStatusCode().value());
        assertEquals(
                "PAID",
                jdbc.queryForObject(
                        "SELECT payment_status FROM payment_transactions WHERE transaction_code=?",
                        String.class,
                        second));
        assertNull(jdbc.queryForObject(
                "SELECT refund_reference FROM payment_transactions WHERE transaction_code=?", String.class, second));
        assertEquals(
                0,
                jdbc.queryForObject(
                        "SELECT count(*) FROM payment_audit_logs WHERE transaction_code=? AND event_type='REFUNDED'",
                        Integer.class,
                        second));
    }

    @Test
    void providerCancellationRequiresARecentTerminalZeroFundObservation() {
        String code = invoice();
        jdbc.update(
                "INSERT INTO payos_orders(transaction_code,shipment_code,customer_id,amount_vnd,provider_state,amount_paid_vnd,last_checked_at) VALUES(?,?,?,1080,'CANCELLED',0,DATE_SUB(now(),INTERVAL 10 MINUTE))",
                code,
                "SHP-" + code,
                code);
        var request = new com.ccadro.payment.dto.request.RefundPaymentRequest();
        request.setReason("Synthetic provider closure checked");
        assertThrows(RuntimeException.class, () -> service.cancelPayment(code, request));
        assertEquals(
                "PENDING",
                jdbc.queryForObject(
                        "SELECT payment_status FROM payment_transactions WHERE transaction_code=?",
                        String.class,
                        code));
        jdbc.update("UPDATE payos_orders SET last_checked_at=now() WHERE transaction_code=?", code);
        assertEquals("CANCELLED", service.cancelPayment(code, request).getPaymentStatus());
        assertNull(jdbc.queryForObject(
                "SELECT refunded_at FROM payment_transactions WHERE transaction_code=?", Object.class, code));
    }
}
