package com.ccadro.security;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ServiceAuthenticationManager implements AuthenticationManager {
    private final IdentityIntrospectionClient identity;

    @Override
    public Authentication authenticate(Authentication input) {
        IdentityIntrospectionClient.Claims claims;
        try {
            claims = identity.introspect((String) input.getCredentials());
        } catch (RuntimeException error) {
            throw new AuthenticationServiceException("Identity unavailable", error);
        }
        if (claims == null
                || !claims.valid()
                || claims.username() == null
                || claims.username().isBlank()) throw new BadCredentialsException("Invalid or revoked session");
        ServiceActor actor = ServiceActor.from(claims);
        return UsernamePasswordAuthenticationToken.authenticated(
                actor,
                null,
                actor.authorities().stream().map(SimpleGrantedAuthority::new).toList());
    }
}
