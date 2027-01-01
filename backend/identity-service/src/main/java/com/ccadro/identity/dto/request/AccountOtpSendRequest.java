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
public class AccountOtpSendRequest {
    @NotBlank(message = "Kênh gửi OTP không được để trống")
    @Pattern(regexp = "(?i)^(EMAIL|SMS)$", message = "Kênh gửi OTP chỉ hỗ trợ EMAIL hoặc SMS")
    private String channel;

    private String target;
}
