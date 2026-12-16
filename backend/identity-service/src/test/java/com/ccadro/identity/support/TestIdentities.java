package com.ccadro.identity.support;

import java.util.Objects;

import org.springframework.aop.framework.ProxyFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ccadro.identity.dto.response.IntrospectResponse;
import com.ccadro.identity.security.IdentityPrincipal;

public final class TestIdentities {
    private TestIdentities() {}

    public static IdentityPrincipal actor(String username, String scope, String hub) {
        return IdentityPrincipal.from(IntrospectResponse.builder()
                .valid(true)
                .username(username)
                .scope(Objects.toString(scope, ""))
                .assignedHubCode(hub)
                .build());
    }

    public static void authenticate(IdentityPrincipal actor) {
        var grants =
                actor.authorities().stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(actor, null, grants));
    }

    @SuppressWarnings("unchecked")
    public static <T> T secured(T target) {
        var factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvisor(AuthorizationManagerBeforeMethodInterceptor.preAuthorize());
        return (T) factory.getProxy();
    }
}
