package com.AnnSavak.AnnSavak.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class AdminTwoFactorFilter extends OncePerRequestFilter {

    private static final long ADMIN_IDLE_TIMEOUT_MS = 15 * 60 * 1000L;
    private static final String ADMIN_LAST_ACTIVITY = "ADMIN_LAST_ACTIVITY";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getServletPath();

        if (!path.startsWith("/admin/")) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated()) {

            filterChain.doFilter(request, response);
            return;
        }

        boolean isAdmin = authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_ADMIN"));

        if (!isAdmin) {
            filterChain.doFilter(request, response);
            return;
        }

        if (path.equals("/admin/2fa/setup") ||
                path.equals("/admin/2fa/verify") ||
                path.equals("/admin/2fa/login")) {

            filterChain.doFilter(request, response);
            return;
        }

        HttpSession session = request.getSession(false);

        boolean verified = session != null &&
                Boolean.TRUE.equals(
                        session.getAttribute("ADMIN_2FA_VERIFIED")
                );

        if (!verified) {
            response.sendRedirect("/admin/2fa/login");
            return;
        }

// Admin idle session timeout: 15 minutes
        long currentTime = System.currentTimeMillis();

        Object lastActivityObject =
                session.getAttribute(ADMIN_LAST_ACTIVITY);

        if (lastActivityObject instanceof Long) {
            long lastActivity = (Long) lastActivityObject;

            if (currentTime - lastActivity >= ADMIN_IDLE_TIMEOUT_MS) {

                session.invalidate();
                SecurityContextHolder.clearContext();

                response.sendRedirect("/login?error=sessionExpired");
                return;
            }
        }

// Update admin's last activity time
        session.setAttribute(ADMIN_LAST_ACTIVITY, currentTime);

        filterChain.doFilter(request, response);
    }
}