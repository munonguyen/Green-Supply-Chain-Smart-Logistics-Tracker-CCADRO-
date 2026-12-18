package com.ccadro.chat.dto.request;

import jakarta.validation.constraints.*;

public record MessageReactionRequest(@NotBlank @Size(max = 16) String emoji, boolean active) {}
