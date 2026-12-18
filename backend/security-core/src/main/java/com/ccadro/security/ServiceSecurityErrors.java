package com.ccadro.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ServiceSecurityErrors implements AuthenticationEntryPoint, AccessDeniedHandler {
    private final ObjectMapper json;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException error)
            throws IOException {
        write(response, 401);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException error)
            throws IOException {
        write(response, 403);
    }

    public void write(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        if (status == 503) response.setHeader("Retry-After", "5");
        json.writeValue(
                response.getWriter(),
                new ErrorBody(
                        status == 401 ? 1002 : status == 403 ? 1003 : 503,
                        status == 401
                                ? "Chưa xác thực người dùng"
                                : status == 403
                                        ? "Bạn không có quyền thực hiện thao tác này"
                                        : "Dịch vụ xác thực tạm thời không khả dụng"));
    }

    public record ErrorBody(int code, String message) {}
}
