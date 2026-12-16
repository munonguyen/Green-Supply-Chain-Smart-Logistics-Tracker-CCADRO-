package com.ccadro.identity.security;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ccadro.identity.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Component("identityAuthorization")
@RequiredArgsConstructor
public class IdentityAuthorization {
    private final UserRepository users;

    public boolean isUser(UUID id, String username) {
        return users.existsByIdAndUsername(id, username);
    }
}
