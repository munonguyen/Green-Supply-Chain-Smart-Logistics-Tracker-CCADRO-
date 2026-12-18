package com.ccadro.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

import com.ccadro.identity.validation.ValidPassword;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ChangePasswordRequest {
    @NotBlank(message = "Mật khẩu hiện tại không được để trống")
    @ToString.Exclude
    String currentPassword;

    @NotBlank(message = "Mật khẩu mới không được để trống")
    @ToString.Exclude
    @ValidPassword
    String newPassword;
}
