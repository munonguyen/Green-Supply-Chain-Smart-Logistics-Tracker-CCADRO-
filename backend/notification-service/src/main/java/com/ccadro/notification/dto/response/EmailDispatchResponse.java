package com.ccadro.notification.dto.response;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailDispatchResponse {
    private String provider;
    private String mode;
    private String status;
    private String toEmail;
    private String subject;
    private String messageId;
    private String detail;
    private Instant dispatchedAt;
}
