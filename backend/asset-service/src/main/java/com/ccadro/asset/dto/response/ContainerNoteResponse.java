package com.ccadro.asset.dto.response;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.*;

public record ContainerNoteResponse(UUID id, String category, String content, String createdBy, Instant createdAt) {}
