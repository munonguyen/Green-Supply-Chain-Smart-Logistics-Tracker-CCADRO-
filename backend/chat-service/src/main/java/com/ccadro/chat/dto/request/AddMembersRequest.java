package com.ccadro.chat.dto.request;

import java.util.List;

import jakarta.validation.constraints.*;

public record AddMembersRequest(@NotEmpty @Size(max = 49) List<@NotBlank @Size(max = 50) String> members) {}
