package com.ccadro.identity.dto.response;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OtpSendResponse {
    private UUID challengeId;
    private String channel;
    private String maskedTarget;
    private String purpose;
    private int expiresInSeconds;
    private int cooldownSeconds;
    private String deliveryMode;
    private String deliveryProvider;
    /** Only populated when deliveryMode == SANDBOX and ccadro.otp.expose-sandbox-code == true. */
    private String sandboxOtpCode;
    /** Populated when ViHAT eOTP Popup integration is enabled (eops_...). */
    private String popupSession;
}
