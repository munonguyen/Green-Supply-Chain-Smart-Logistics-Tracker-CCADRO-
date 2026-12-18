package com.ccadro.identity.dto.response;

import java.util.Date;
import java.util.List;

import com.ccadro.identity.entity.BusinessRole;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AuthenticationResponse {
    @ToString.Exclude
    String token;

    Date expiryToken;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ToString.Exclude
    String refreshToken;

    Date refreshExpiry;
    String sessionId;
    String username;
    String role;

    public BusinessRole getBusinessRole() {
        return BusinessRole.forProfile(role);
    }

    String assignedHubCode;
    String assignedShipperCode;
    List<String> permissions;
    Boolean mustChangePassword;
}
