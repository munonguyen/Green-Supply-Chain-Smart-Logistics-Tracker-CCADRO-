package com.ccadro.notification.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RelayRetryRequest(@NotBlank @Size(max = 500) String reason) {}
