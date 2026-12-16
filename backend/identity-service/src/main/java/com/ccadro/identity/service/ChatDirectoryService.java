package com.ccadro.identity.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.identity.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatDirectoryService {
    private final UserRepository users;

    public List<Map<String, String>> listActiveAccounts() {
        return users.findAll().stream()
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()) && "ACTIVE".equals(u.getStatus()))
                .filter(u -> u.getLockedUntil() == null || !u.getLockedUntil().isAfter(java.time.Instant.now()))
                .map(u -> {
                    String name = ((u.getFirstName() == null ? "" : u.getFirstName()) + " "
                                    + (u.getLastName() == null ? "" : u.getLastName()))
                            .trim();
                    String role = u.getRoles() == null
                            ? "USER"
                            : u.getRoles().stream()
                                    .map(r -> r.getName())
                                    .sorted()
                                    .findFirst()
                                    .orElse("USER");
                    return java.util.Map.of(
                            "username",
                            u.getUsername(),
                            "fullName",
                            name.isBlank() ? u.getUsername() : name,
                            "role",
                            role.replaceFirst("^ROLE_", ""));
                })
                .sorted(java.util.Comparator.comparing(u -> u.get("username")))
                .toList();
    }
}
