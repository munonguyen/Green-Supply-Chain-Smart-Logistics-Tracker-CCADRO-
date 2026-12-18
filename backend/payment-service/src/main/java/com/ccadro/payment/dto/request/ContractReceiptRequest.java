package com.ccadro.payment.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ContractReceiptRequest(@NotNull @Pattern(regexp = "[a-f0-9]{64}") String documentSha256) {}
