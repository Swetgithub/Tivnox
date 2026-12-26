package com.tivnox.server.shared;

import java.io.IOException;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class MustChangePasswordFilter extends OncePerRequestFilter {

    private final JdbcTemplate jdbc;

    public MustChangePasswordFilter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        if (allowed(path)) {
            filterChain.doFilter(request, response);
            return;
        }
        Boolean mustChange = jdbc.queryForObject(
                "select tivnox_user_must_change_password(?)",
                Boolean.class,
                UUID.fromString(jwt.getSubject()));
        if (Boolean.TRUE.equals(mustChange)) {
            ApiExceptionHandler.write(
                    response,
                    HttpStatus.FORBIDDEN,
                    "PASSWORD_CHANGE_REQUIRED",
                    "Change your password before continuing.");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean allowed(String path) {
        return path.equals("/api/v1/auth/me")
                || path.equals("/api/v1/auth/password")
                || path.equals("/api/v1/auth/logout")
                || path.equals("/api/v1/auth/refresh")
                || path.startsWith("/actuator/");
    }
}
