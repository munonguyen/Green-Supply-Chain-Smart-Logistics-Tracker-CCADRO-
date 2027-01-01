package com.ccadro.identity.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountOtpVerifyRequest {
    @NotNull(message = "Thiếu mã phiên OTP (challengeId)")
    private UUID challengeId;

    @Pattern(regexp = "^(\\d{6})?$", message = "Mã OTP phải gồm đúng 6 chữ số")
    private String otpCode;

    /** Result token (eopr_...) returned by eOTP Popup SDK for server-side verification. */
    private String popupResult;
}
