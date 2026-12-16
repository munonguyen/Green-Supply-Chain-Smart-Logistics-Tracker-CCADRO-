package com.ccadro.payment.dto.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundPaymentRequest {
    private String reason;
    private String actor;
    private String refundReference;
    private Long refundedAmountVnd;
}
