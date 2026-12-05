
package com.AnnSavak.AnnSavak.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.security.web.authentication.logout.LogoutFilter;

@Configuration
public class SecurityConfig {

    private final AdminTwoFactorFilter adminTwoFactorFilter;
    private final com.AnnSavak.AnnSavak.repository.UserRepository userRepository;
    private final String recaptchaSecret;
    private final LoginRateLimitService loginRateLimitService;
    private final String recaptchaExpectedHostname;

    public SecurityConfig(
            AdminTwoFactorFilter adminTwoFactorFilter,
            com.AnnSavak.AnnSavak.repository.UserRepository userRepository,
            @Value("${google.recaptcha.secret:}") String recaptchaSecret,
            @Value("${google.recaptcha.expected-hostname:}") String recaptchaExpectedHostname,
            LoginRateLimitService loginRateLimitService) {

        this.adminTwoFactorFilter = adminTwoFactorFilter;
        this.userRepository = userRepository;
        this.recaptchaSecret = recaptchaSecret;
        this.loginRateLimitService = loginRateLimitService;
        this.recaptchaExpectedHostname=recaptchaExpectedHostname;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http
                
                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(
                                "/",
                                "/register",
                                "/login",
                                "/forgot-password",
                                "/reset-password",
                                "/style.css",
                                "/css/**",
                                "/js/**",
                                "/images/**"
                        ).permitAll()

                        .requestMatchers("/restaurant/**")
                        .hasAuthority("ROLE_RESTAURANT")

                        .requestMatchers("/ngo/**")
                        .hasAuthority("ROLE_NGO")

                        .requestMatchers("/donor/**").hasAnyAuthority(
                                "ROLE_RESTAURANT",
                                "ROLE_HOTEL",
                                "ROLE_BANQUET_HALL",
                                "ROLE_CATERING",
                                "ROLE_HOSPITAL",
                                "ROLE_EVENT_ORGANIZER"
                        )

                        .requestMatchers("/recipient/**").hasAnyAuthority(
                                "ROLE_NGO",
                                "ROLE_OLD_AGE_HOME",
                                "ROLE_CHILD_CARE_HOME",
                                "ROLE_SHELTER_HOME",
                                "ROLE_COMPOSTING_PARTNER",
                                "ROLE_WASTE_MANAGEMENT_PARTNER",
                                "ROLE_GAUSHALA"
                        )

                        .requestMatchers("/admin/**")
                        .hasAuthority("ROLE_ADMIN")

                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session
                        .sessionFixation(sessionFixation ->
                                sessionFixation.changeSessionId()
                        )
                        .maximumSessions(1)
                        .maxSessionsPreventsLogin(false)
                        .expiredUrl("/login?expired")
                        .sessionRegistry(sessionRegistry())
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessUrl("/login?logout")
                        .permitAll()
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler((request, response, authentication) -> {



                            if (authentication.getAuthorities().stream()
                                    .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {

                                response.sendRedirect("/admin/2fa/setup");

                            } else if (authentication.getAuthorities().stream()
                                    .anyMatch(a -> java.util.Set.of(
                                            "ROLE_RESTAURANT",
                                            "ROLE_HOTEL",
                                            "ROLE_BANQUET_HALL",
                                            "ROLE_CATERING",
                                            "ROLE_HOSPITAL",
                                            "ROLE_EVENT_ORGANIZER"
                                    ).contains(a.getAuthority()))) {

                                response.sendRedirect("/donor/dashboard");

                            } else if (authentication.getAuthorities().stream()
                                    .anyMatch(a -> java.util.Set.of(
                                            "ROLE_NGO",
                                            "ROLE_OLD_AGE_HOME",
                                            "ROLE_CHILD_CARE_HOME",
                                            "ROLE_SHELTER_HOME",
                                            "ROLE_COMPOSTING_PARTNER",
                                            "ROLE_WASTE_MANAGEMENT_PARTNER",
                                            "ROLE_GAUSHALA"
                                    ).contains(a.getAuthority()))) {

                                response.sendRedirect("/recipient/dashboard");

                            } else {
                                response.sendRedirect("/");
                            }
                        })
                        .failureHandler((request, response, exception) -> {

                            if (exception instanceof BadCredentialsException) {

                                boolean blocked = loginRateLimitService.recordFailedAttempt(
                                        request.getRemoteAddr()
                                );

                                if (blocked) {
                                    response.sendRedirect("/login?error=rateLimit");
                                    return;
                                }
                            }

                            String email = request.getParameter("username");

                            if (email == null || email.isBlank()) {
                                email = request.getParameter("email");
                            }

                            var user = email == null
                                    ? java.util.Optional.<com.AnnSavak.AnnSavak.entity.User>empty()
                                    : userRepository.findByEmail(email);

                            if (user.isPresent()) {
                                var account = user.get();

                                if ("SUSPENDED".equals(account.getAccountStatus())) {
                                    response.sendRedirect("/login?error=suspended");
                                    return;
                                }

                                if (!"ADMIN".equals(account.getRole())
                                        && !"APPROVED".equals(account.getStatus())) {
                                    response.sendRedirect("/login?error=pending");
                                    return;
                                }
                            }

                            response.sendRedirect("/login?error=true");
                        })

                        .permitAll()
                )
                .addFilterAfter(
                        new LoginRateLimitFilter(loginRateLimitService),
                        LogoutFilter.class
                )
                .addFilterAfter(
                        new RecaptchaValidationFilter(recaptchaSecret, recaptchaExpectedHostname),
                        LoginRateLimitFilter.class
                )
                .addFilterAfter(
                        adminTwoFactorFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }

    @Bean
    public FilterRegistrationBean<AdminTwoFactorFilter>
    adminTwoFactorFilterRegistration(AdminTwoFactorFilter filter) {

        FilterRegistrationBean<AdminTwoFactorFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }

    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
