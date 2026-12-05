
package com.AnnSavak.AnnSavak.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class LoginRateLimitFilter extends OncePerRequestFilter {

    private final LoginRateLimitService rateLimitService;

    public LoginRateLimitFilter(LoginRateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod())
                && "/login".equals(request.getServletPath()));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String ipAddress = request.getRemoteAddr();

        if (rateLimitService.isBlocked(ipAddress)) {
            response.sendRedirect(
                    request.getContextPath() + "/login?error=rateLimit"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }
}
