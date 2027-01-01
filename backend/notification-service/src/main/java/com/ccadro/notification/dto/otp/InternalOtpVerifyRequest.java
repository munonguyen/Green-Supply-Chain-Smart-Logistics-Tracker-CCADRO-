package com.ccadro.notification.dto.otp;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InternalOtpVerifyRequest {
    @NotBlank(message = "Nhà cung cấp OTP không được để trống")
    private String provider;

    private String requestId;

    private String otpCode;

    private String popupResult;

    private String phone;
}
