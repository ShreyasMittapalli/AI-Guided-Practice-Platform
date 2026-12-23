package com.aiguidedpractice.backend.auth.config;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

class MustChangePasswordFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof Jwt jwt
                && Boolean.TRUE.equals(jwt.getClaimAsBoolean("mustChangePassword"))
                && !isAllowedWhileChangingPassword(request.getRequestURI())) {
            writeProblem(response, HttpStatus.FORBIDDEN, "Password change required");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean isAllowedWhileChangingPassword(String path) {
        return path.equals("/api/v1/auth/password")
                || path.equals("/api/v1/auth/logout")
                || path.equals("/api/v1/auth/refresh");
    }

    private static void writeProblem(HttpServletResponse response, HttpStatus status,
                                     String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"status\":" + status.value() + ",\"title\":\""
                + status.getReasonPhrase() + "\",\"detail\":\"" + detail + "\"}");
    }
}
