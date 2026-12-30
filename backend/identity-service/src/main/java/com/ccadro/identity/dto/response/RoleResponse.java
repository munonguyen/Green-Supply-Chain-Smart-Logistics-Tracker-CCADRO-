package com.ccadro.identity.dto.response;

import com.ccadro.identity.entity.BusinessRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RoleResponse {
    String name;
    @com.fasterxml.jackson.annotation.JsonProperty(access=com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    public BusinessRole getBusinessRole() {
        return BusinessRole.forProfile(name);
    }

    String description;
    boolean systemFixed;
    Set<PermissionResponse> permissions;
}

