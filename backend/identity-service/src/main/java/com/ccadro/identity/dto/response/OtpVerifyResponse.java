package com.ccadro.identity.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OtpVerifyResponse {
    private boolean verified;
    private String channel;
    private String maskedTarget;
    private String purpose;
    private String verificationToken;
    private int expiresInSeconds;
}
