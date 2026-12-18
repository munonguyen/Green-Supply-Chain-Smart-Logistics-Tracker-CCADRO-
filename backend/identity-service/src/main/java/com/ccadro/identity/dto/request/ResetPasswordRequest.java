package com.ccadro.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

import com.ccadro.identity.validation.ValidPassword;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ResetPasswordRequest {
    @NotBlank(message = "Mật khẩu mới không được để trống")
    @ToString.Exclude
    @ValidPassword
    String newPassword;
}
