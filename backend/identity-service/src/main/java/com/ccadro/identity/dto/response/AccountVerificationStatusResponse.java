package com.ccadro.identity.dto.response;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountVerificationStatusResponse {
    private String email;
    private boolean emailVerified;
    private Instant emailVerifiedAt;
    private String phoneNumber;
    private boolean phoneVerified;
    private Instant phoneVerifiedAt;
}
