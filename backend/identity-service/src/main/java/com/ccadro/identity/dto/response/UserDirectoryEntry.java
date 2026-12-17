package com.ccadro.identity.dto.response;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Operational account selector; HR, contact and security details stay in Admin/own profile. */
public record UserDirectoryEntry(
        UUID id,
        String username,
        String firstName,
        String lastName,
        String status,
        String assignedHubCode,
        String assignedShipperCode,
        Set<RoleName> roles) {
    public record RoleName(String name) {}

    public static UserDirectoryEntry from(UserResponse user) {
        return new UserDirectoryEntry(
                user.getId(),
                user.getUsername(),
                user.getFirstName(),
                user.getLastName(),
                user.getStatus(),
                user.getAssignedHubCode(),
                user.getAssignedShipperCode(),
                user.getRoles() == null
                        ? Set.of()
                        : user.getRoles().stream()
                                .map(r -> new RoleName(r.getName()))
                                .collect(Collectors.toUnmodifiableSet()));
    }
}
