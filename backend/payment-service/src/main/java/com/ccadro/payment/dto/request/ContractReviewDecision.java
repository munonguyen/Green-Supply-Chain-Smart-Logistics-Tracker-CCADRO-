package com.ccadro.payment.dto.request;

import jakarta.validation.constraints.*;

public record ContractReviewDecision(
        boolean approve,
        boolean companyRegistryChecked,
        boolean signerAuthorityChecked,
        boolean signatureValidated,
        boolean documentMatched,
        @Size(max = 2000) String evidenceReference,
        @Size(max = 2000) String reason) {}
