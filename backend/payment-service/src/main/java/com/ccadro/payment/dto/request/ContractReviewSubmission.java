package com.ccadro.payment.dto.request;

import jakarta.validation.constraints.*;

public record ContractReviewSubmission(
        @NotBlank @Size(max = 200) String representativeName,
        @Size(max = 500) String authorityReference,
        @Pattern(regexp = "[a-f0-9]{64}") @NotNull String documentSha256,
        @NotBlank @Size(max = 2_666_668) String signedPdfBase64,
        @Size(max = 2_666_668) String authorityPdfBase64) {}
