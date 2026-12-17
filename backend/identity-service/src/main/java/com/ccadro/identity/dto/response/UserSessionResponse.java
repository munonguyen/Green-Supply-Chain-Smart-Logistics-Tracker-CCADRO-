package com.ccadro.identity.dto.response;

import java.time.Instant;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UserSessionResponse {
    UUID sessionId;
    String username;
    String deviceInfo;
    String ipAddress;
    Instant issuedAt;
    Instant lastRefreshedAt;
    Instant expiresAt;
    boolean current;
}
