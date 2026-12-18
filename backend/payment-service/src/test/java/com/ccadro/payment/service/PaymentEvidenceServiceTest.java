package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.configuration.EvidenceProperties;
import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.repository.B2bContractRepository;
import com.ccadro.payment.repository.ContractSlaEventRepository;
import com.ccadro.payment.repository.custom.PaymentEvidenceRepositoryCustomImpl;
import com.fasterxml.jackson.databind.ObjectMapper;

class PaymentEvidenceServiceTest {
    @Test
    void archivesContractPaymentAndExactBytesWithStableEventId() throws Exception {
        var jdbc = mock(JdbcTemplate.class);
        var contracts = mock(B2bContractRepository.class);
        var sla = mock(ContractSlaEventRepository.class);
        var mapper = new ObjectMapper().findAndRegisterModules();
        var service = new PaymentEvidenceService(
                new PaymentEvidenceRepositoryCustomImpl(jdbc), mapper, contracts, sla, new EvidenceProperties());
        var tx = PaymentTransaction.builder()
                .transactionCode("PAY-1")
                .invoiceNumber("INV-1")
                .shipmentCode("SH-1")
                .customerId("C1")
                .customerName("<script>alert(1)</script>")
                .createdByUsername("alice")
                .receiptEmail("alice@example.com")
                .paidAt(Instant.parse("2026-11-16T00:00:00Z"))
                .totalAmountVnd(108000L)
                .paymentStatus("PAID")
                .build();
        var contract = B2bContract.builder()
                .contractNumber("HD-1")
                .customerId("C1")
                .contractStatus("SIGNED_ACTIVE")
                .build();
        when(contracts.findTopByShipmentCodeOrderByCreatedAtDesc("SH-1")).thenReturn(Optional.of(contract));
        when(sla.findByContractNumberOrderByCreatedAtDesc("HD-1")).thenReturn(List.of());
        byte[] signedCopy = ContractIssueDocument.render(contract, Map.of("company_name", "QA signed return"));
        when(jdbc.queryForList(
                        "SELECT signed_pdf FROM contract_review WHERE contract_number=? AND status='APPROVED'", "HD-1"))
                .thenReturn(List.of(Map.of("signed_pdf", signedCopy)));
        service.capture(tx);
        service.capture(tx);
        var all = mockingDetails(jdbc).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("update"))
                .toList();
        assertEquals(2, all.size());
        Object[] args = all.get(0).getRawArguments();
        Object[] values = (Object[]) args[1];
        assertEquals(((Object[]) all.get(1).getRawArguments()[1])[0], values[0]);
        assertArrayEquals(signedCopy, Base64.getDecoder().decode((String) values[10]));
        String snapshot = (String) values[4], html = (String) values[6];
        assertEquals(PaymentEvidenceService.sha256(snapshot), values[5]);
        assertEquals(PaymentEvidenceService.sha256(html), values[7]);
        assertTrue(snapshot.contains("HD-1"));
        assertTrue(snapshot.contains("108000"));
        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(args[0].toString().replaceAll("\\s+", " ").contains("ON DUPLICATE KEY UPDATE"));
    }

    @Test
    void downloadRequiresOwnerOrExactAdminRole() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq("PAY-1")))
                .thenReturn(List.of(Map.of("owner_username", "alice", "delivery_status", "PENDING")));
        var service = new PaymentEvidenceService(
                new PaymentEvidenceRepositoryCustomImpl(jdbc),
                new ObjectMapper(),
                mock(B2bContractRepository.class),
                mock(ContractSlaEventRepository.class),
                new EvidenceProperties());
        assertThrows(ResponseStatusException.class, () -> service.get("PAY-1", "bob", "ROLE_ADMINISTRATOR"));
        assertDoesNotThrow(() -> service.get("PAY-1", "alice", "ROLE_CUSTOMER"));
    }

    @Test
    void corruptApprovedRecordWithoutSignedPdfFailsClosedInsteadOfInventingReceipt() {
        var jdbc = mock(JdbcTemplate.class);
        var contracts = mock(B2bContractRepository.class);
        var service = new PaymentEvidenceService(
                new PaymentEvidenceRepositoryCustomImpl(jdbc),
                new ObjectMapper().findAndRegisterModules(),
                contracts,
                mock(ContractSlaEventRepository.class),
                new EvidenceProperties());
        var tx = PaymentTransaction.builder()
                .transactionCode("PAY-MISSING")
                .shipmentCode("SHIP")
                .customerId("BUYER")
                .paymentStatus("PAID")
                .totalAmountVnd(1080L)
                .build();
        var contract = B2bContract.builder()
                .contractNumber("CONTRACT")
                .customerId("BUYER")
                .build();
        when(contracts.findTopByShipmentCodeOrderByCreatedAtDesc("SHIP")).thenReturn(Optional.of(contract));
        var row = new HashMap<String, Object>();
        row.put("signed_pdf", null);
        when(jdbc.queryForList(
                        "SELECT signed_pdf FROM contract_review WHERE contract_number=? AND status='APPROVED'",
                        "CONTRACT"))
                .thenReturn(List.of(row));
        var failure = assertThrows(ResponseStatusException.class, () -> service.capture(tx));
        assertEquals(409, failure.getStatusCode().value());
        assertTrue(mockingDetails(jdbc).getInvocations().stream()
                .noneMatch(call -> call.getMethod().getName().equals("update")));
    }
}
