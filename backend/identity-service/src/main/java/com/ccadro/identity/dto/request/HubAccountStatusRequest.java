package com.ccadro.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record HubAccountStatusRequest(
        @NotBlank @Pattern(regexp = "ACTIVE|LOCKED", message = "Trạng thái phải là ACTIVE hoặc LOCKED")
                String status) {}
