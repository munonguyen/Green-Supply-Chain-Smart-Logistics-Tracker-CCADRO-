package com.ccadro.notification.dto.otp;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InternalOtpSendRequest {
    @NotBlank(message = "Kênh gửi OTP không được để trống")
    @Pattern(regexp = "(?i)^(EMAIL|SMS)$", message = "Kênh gửi OTP chỉ hỗ trợ EMAIL hoặc SMS")
    private String channel;

    @NotBlank(message = "Địa chỉ nhận OTP không được để trống")
    private String target;

    @NotBlank(message = "Mã OTP không được để trống")
    @Pattern(regexp = "^\\d{6}$", message = "Mã OTP phải gồm đúng 6 chữ số")
    private String otpCode;

    @NotBlank(message = "Mục đích OTP không được để trống")
    private String purpose;

    private String recipientName;

    @Min(1)
    @Max(30)
    @Builder.Default
    private int ttlMinutes = 5;

    private String referenceCode;
}
