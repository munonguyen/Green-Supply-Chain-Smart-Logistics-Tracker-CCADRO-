package com.ccadro.chat.dto.request;

import jakarta.validation.constraints.*;

public record UpdatePreferencesRequest(Boolean pinned, Boolean muted) {}
