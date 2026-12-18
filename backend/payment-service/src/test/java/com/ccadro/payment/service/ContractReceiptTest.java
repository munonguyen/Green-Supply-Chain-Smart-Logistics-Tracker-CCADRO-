package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.dto.request.ContractReceiptRequest;
import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.repository.B2bContractRepository;
import com.ccadro.payment.repository.custom.ContractReviewRepositoryCustom;
import com.ccadro.payment.validation.ContractPdfValidator;
import com.fasterxml.jackson.databind.ObjectMapper;

class ContractReceiptTest {
    private final ContractReviewRepositoryCustom queries = mock(ContractReviewRepositoryCustom.class);
    private final B2bContractRepository contracts = mock(B2bContractRepository.class);
    private final FinancialActorAccess access = mock(FinancialActorAccess.class);
    private final ContractReviewService service =
            new ContractReviewService(queries, contracts, access, new ObjectMapper(), new ContractPdfValidator());
    private final String digest = "a".repeat(64);

    @BeforeEach
    void setup() {
        when(contracts.findByContractNumber("HD-1"))
                .thenReturn(Optional.of(B2bContract.builder()
                        .contractNumber("HD-1")
                        .customerId("BUYER")
                        .build()));
        when(queries.lockContractReview("HD-1")).thenReturn(List.of(Map.of("document_sha256", digest)));
        when(queries.findContractReview("HD-1"))
                .thenReturn(List.of(Map.of("document_sha256", digest, "status", "INVITED")));
    }

    @Test
    void receiptUsesCurrentVersionAndActorButNeverWritesEmailStatus() {
        when(queries.hasPortalReceipt("HD-1", "buyer", digest)).thenReturn(true);
        var result = service.acknowledgeReceipt("HD-1", new ContractReceiptRequest(digest), "buyer", "ROLE_CUSTOMER");
        assertEquals(true, result.get("portal_received_by_me"));
        verify(access).requireCustomerRole("ROLE_CUSTOMER");
        verify(queries).insertPortalReceipt("HD-1", "buyer", digest);
        verify(queries, never()).countContractMailOutbox(anyString());
        verify(contracts, never()).save(any());
    }

    @Test
    void staleReceiptCannotWriteOrConfirmDelivery() {
        var error = assertThrows(
                ResponseStatusException.class,
                () -> service.acknowledgeReceipt(
                        "HD-1", new ContractReceiptRequest("b".repeat(64)), "buyer", "ROLE_CUSTOMER"));
        assertEquals(409, error.getStatusCode().value());
        verify(queries, never()).insertPortalReceipt(anyString(), anyString(), anyString());
    }

    @Test
    void foreignOwnerIsRejectedBeforeLockOrWrite() {
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN))
                .when(access)
                .requireCustomer("BUYER", "foreign", "ROLE_CUSTOMER");
        assertThrows(
                ResponseStatusException.class,
                () -> service.acknowledgeReceipt(
                        "HD-1", new ContractReceiptRequest(digest), "foreign", "ROLE_CUSTOMER"));
        verifyNoInteractions(queries);
    }
}
