package com.ccadro.chat.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.ccadro.chat.dto.ChatActor;
import com.ccadro.security.ServiceActor;

/** Adapts the filter-verified HTTP identity; socket handshakes retain their own verifier. */
@Component
public class ChatAuthenticationInterceptor implements HandlerInterceptor {
    public static final String ACTOR_ATTRIBUTE = "chatActor";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !(authentication.getPrincipal() instanceof ServiceActor actor)
                || actor.internal()) throw new AccessDeniedException("Chat requires a user session");
        String role = actor.authorities().stream()
                .filter(value -> value.startsWith("ROLE_"))
                .sorted()
                .findFirst()
                .orElse("ROLE_USER")
                .substring(5);
        request.setAttribute(
                ACTOR_ATTRIBUTE, new ChatActor(actor.username(), role, request.getHeader("Authorization")));
        return true;
    }
}
