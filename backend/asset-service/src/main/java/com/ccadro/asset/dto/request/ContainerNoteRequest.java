package com.ccadro.asset.dto.request;

import jakarta.validation.constraints.*;

public record ContainerNoteRequest(
        @NotBlank @Pattern(regexp = "OPERATIONS|DELAY|DEVICE|CARGO|HANDOVER") String category,
        @NotBlank @Size(max = 2000) String content) {}
