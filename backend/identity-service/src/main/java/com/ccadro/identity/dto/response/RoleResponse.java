package com.ccadro.identity.dto.response;

import java.util.Set;

import com.ccadro.identity.entity.BusinessRole;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RoleResponse {
    String name;

    public BusinessRole getBusinessRole() {
        return BusinessRole.forProfile(name);
    }

    String description;
    boolean systemFixed;
    Set<PermissionResponse> permissions;
}
