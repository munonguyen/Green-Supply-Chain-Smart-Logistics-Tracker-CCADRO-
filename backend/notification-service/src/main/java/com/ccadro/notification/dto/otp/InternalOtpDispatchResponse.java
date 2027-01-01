package com.ccadro.notification.dto.otp;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InternalOtpDispatchResponse {
    private String channel;
    private String provider;
    private String mode;
    private String status;
    private String messageId;
    private String detail;
    private boolean externalManaged;
    private String sandboxCode;
    private String popupSession;
    private Instant dispatchedAt;
}
