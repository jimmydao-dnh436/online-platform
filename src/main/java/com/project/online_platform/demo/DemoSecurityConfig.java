package com.project.online_platform.demo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Demo profile only: lets the Learning and Administration endpoints through without an access token, so that
 * demo/run-demo.ps1 can keep identifying the caller with {@code X-User-Id} and {@code X-User-Role}
 * ({@code app.dev.allow-user-id-header=true} in application-demo.yaml, read by CurrentUserProvider).
 * <p>
 * This chain is checked before the JWT chain of the auth module and only matches /api/v1/learning/** and
 * /api/v1/admin/**; every other path (login, register, refresh...) still goes through the JWT chain.
 * It does not exist outside the {@code demo} profile.
 */
@Configuration
@Profile("demo")
class DemoSecurityConfig {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    SecurityFilterChain demoSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/v1/learning/**", "/api/v1/admin/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
