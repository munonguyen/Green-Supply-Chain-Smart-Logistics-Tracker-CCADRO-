package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ccadro.payment.entity.B2bContract;

class ContractReturnChecksTest {
    byte[] document(String notes) {
        return ContractIssueDocument.render(
                B2bContract.builder().contractNumber("HD-TEST").notes(notes).build(),
                Map.of("company_name", "QA doanh nghiệp"));
    }

    @Test
    void identicalTextDoesNotImplySignatureValidity() {
        byte[] pdf = document("Cước thỏa thuận");
        assertEquals("TEXT_MATCH", ContractReturnChecks.textCheck(pdf, pdf));
        assertFalse(ContractReturnChecks.hasSignature(pdf));
    }

    @Test
    void changedContractRequiresManualComparison() {
        assertEquals(
                "MANUAL_COMPARISON_REQUIRED",
                ContractReturnChecks.textCheck(document("Giá trị ban đầu"), document("Giá trị thay đổi")));
    }
}
