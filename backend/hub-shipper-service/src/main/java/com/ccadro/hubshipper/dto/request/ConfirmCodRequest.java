package com.ccadro.hubshipper.dto.request;

import jakarta.validation.constraints.*;

public record ConfirmCodRequest(@NotBlank @Size(min = 10, max = 300) String evidenceReference) {}
