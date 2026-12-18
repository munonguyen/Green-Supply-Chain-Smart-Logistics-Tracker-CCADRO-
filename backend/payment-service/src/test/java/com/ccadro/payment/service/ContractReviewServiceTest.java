package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.dto.request.ContractReviewDecision;
import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.repository.B2bContractRepository;
import com.ccadro.payment.repository.custom.ContractReviewRepositoryCustomImpl;
import com.ccadro.payment.validation.ContractPdfValidator;
import com.fasterxml.jackson.databind.ObjectMapper;

class ContractReviewServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final B2bContractRepository contracts = mock(B2bContractRepository.class);
    private final FinancialActorAccess access = mock(FinancialActorAccess.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final ContractReviewService service = new ContractReviewService(
            new ContractReviewRepositoryCustomImpl(jdbc), contracts, access, json, new ContractPdfValidator());
    private B2bContract contract;
    private Map<String, Object> row;

    @BeforeEach
    void setup() throws Exception {
        contract = B2bContract.builder()
                .contractNumber("HD-TEST")
                .contractType("MASTER_MSA")
                .customerId("BUYER")
                .contractStatus("DRAFT")
                .build();
        row = new HashMap<>(Map.of(
                "status",
                "PENDING_REVIEW",
                "invited_by",
                "issuer",
                "submitted_by",
                "buyer",
                "document_snapshot",
                json.writeValueAsString(contract),
                "signed_pdf_sha256",
                "a".repeat(64)));
        when(contracts.findByContractNumber("HD-TEST")).thenReturn(Optional.of(contract));
        when(jdbc.queryForList("SELECT * FROM contract_review WHERE contract_number=? FOR UPDATE", "HD-TEST"))
                .thenReturn(List.of(row));
    }

    ContractReviewDecision approve() {
        return new ContractReviewDecision(true, true, true, true, true, "LEGAL-REVIEW-123", null);
    }

    @Test
    void tripContractCannotBeIssuedBeforeOfficialCooperation() {
        contract.setContractType("SPOT_TRIP");
        when(contracts.findTopByCustomerIdAndContractTypeAndContractStatusOrderByCreatedAtDesc(
                        "BUYER", "MASTER_MSA", "SIGNED_ACTIVE"))
                .thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> service.invite("HD-TEST", "issuer", "ROLE_ADMIN"));
        verify(contracts, never()).save(any());
    }

    @Test
    void issuerAndSubmitterCannotApproveTheirOwnContract() {
        assertThrows(ResponseStatusException.class, () -> service.review("HD-TEST", approve(), "issuer", "ROLE_ADMIN"));
        assertThrows(ResponseStatusException.class, () -> service.review("HD-TEST", approve(), "buyer", "ROLE_ADMIN"));
        verify(contracts, never()).save(any());
    }

    @Test
    void changedIssuedTermsBlockApproval() {
        row.put("representative_name", "QA representative");
        when(jdbc.queryForList(
                        "SELECT representative_name FROM companies WHERE company_code=? AND"
                                + " kyc_status='VERIFIED' AND is_deleted=false",
                        "BUYER"))
                .thenReturn(List.of(Map.of("representative_name", "QA representative")));
        contract.setContractValueVnd(1L);
        assertThrows(
                ResponseStatusException.class, () -> service.review("HD-TEST", approve(), "reviewer", "ROLE_ADMIN"));
        verify(contracts, never()).save(any());
    }

    @Test
    void incompleteVerificationCannotActivate() {
        var incomplete = new ContractReviewDecision(true, true, false, true, true, "LEGAL-123", null);
        assertThrows(
                ResponseStatusException.class, () -> service.review("HD-TEST", incomplete, "reviewer", "ROLE_ADMIN"));
        assertEquals("DRAFT", contract.getContractStatus());
    }

    @Test
    void independentReviewerActivatesOnlyAfterAllChecks() {
        row.put("representative_name", "QA representative");
        when(jdbc.queryForList(
                        "SELECT representative_name FROM companies WHERE company_code=? AND"
                                + " kyc_status='VERIFIED' AND is_deleted=false",
                        "BUYER"))
                .thenReturn(List.of(Map.of("representative_name", "QA representative")));
        service.review("HD-TEST", approve(), "reviewer", "ROLE_ADMIN");
        assertEquals("SIGNED_ACTIVE", contract.getContractStatus());
        assertEquals("buyer", contract.getSignedByCustomerUser());
        assertEquals("SHA256:" + "a".repeat(64), contract.getCustomerSignatureHash());
        verify(contracts).save(contract);
    }
}
