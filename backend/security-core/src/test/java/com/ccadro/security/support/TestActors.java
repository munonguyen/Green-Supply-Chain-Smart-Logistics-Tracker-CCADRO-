package com.ccadro.security.support;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.springframework.aop.framework.ProxyFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ccadro.security.ServiceActor;

/** Explicit identities for unit tests; production identities only come from verified introspection. */
public final class TestActors {
    private TestActors() {}

    public static ServiceActor actor(String username, String scope) {
        return new ServiceActor(
                username,
                username + "@example.test",
                "QA-A",
                Arrays.stream(scope.split("\\s+")).filter(s -> !s.isBlank()).collect(Collectors.toSet()),
                null,
                null,
                "fixture-session",
                false);
    }

    public static void authenticate(ServiceActor actor) {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        actor,
                        null,
                        actor.authorities().stream()
                                .map(SimpleGrantedAuthority::new)
                                .toList()));
    }

    @SuppressWarnings("unchecked")
    public static <T> T secured(T target) {
        ProxyFactory factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvisor(AuthorizationManagerBeforeMethodInterceptor.preAuthorize());
        return (T) factory.getProxy();
    }
}
