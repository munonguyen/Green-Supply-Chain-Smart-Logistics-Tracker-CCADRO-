package com.ccadro.identity.dto.request;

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
public class SendOtpRequest {
    @NotBlank(message = "Kênh gửi OTP không được để trống")
    @Pattern(regexp = "(?i)^(EMAIL|SMS)$", message = "Kênh gửi OTP chỉ hỗ trợ EMAIL hoặc SMS")
    private String channel;

    @NotBlank(message = "Email hoặc số điện thoại không được để trống")
    private String target;

    @NotBlank(message = "Mục đích xác thực không được để trống")
    @Pattern(regexp = "(?i)^(REGISTER|FORGOT_PASSWORD)$", message = "Mục đích OTP không hợp lệ")
    private String purpose;
}
