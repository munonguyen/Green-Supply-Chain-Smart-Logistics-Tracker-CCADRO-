package com.ccadro.notification.dto.otp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InternalOtpVerifyResponse {
    private boolean verified;
    private String status;
    private int remainingAttempts;
    private String detail;
}
