package com.project.online_platform.pkg.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;//Phu
import org.springframework.security.web.SecurityFilterChain;

/**
 * HTTP security for the whole application: stateless authentication with bearer tokens.
 * Lives in pkg because it protects the endpoints of every module.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final RateLimitFilter rateLimitFilter;

    public SecurityConfig(RateLimitFilter rateLimitFilter) {
        this.rateLimitFilter = rateLimitFilter;
    } //Phu

    /** POST endpoints that must be reachable without an access token. */
    private static final String[] PUBLIC_POST_ENDPOINTS = {
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout"
    };

    /**
     * GET endpoints of the API documentation (Swagger UI and the OpenAPI JSON it reads). Public so the
     * documentation can be opened before logging in; switch them off on production with
     * {@code springdoc.api-docs.enabled=false} and {@code springdoc.swagger-ui.enabled=false}.
     */
    private static final String[] PUBLIC_DOCS_ENDPOINTS = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**"
    };

    /**
     * The entry point for checking a username and password. Spring Boot builds it with a
     * {@code DaoAuthenticationProvider} that uses the application's {@code UserDetailsService} and
     * {@code PasswordEncoder} beans, so nothing is wired by hand here.
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Tokens travel in a header, not in cookies, so there is no session for CSRF to attack.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_DOCS_ENDPOINTS).permitAll()
                        // Spring forwards unhandled errors to /error; blocking it would hide the real status.
                        .requestMatchers("/error").permitAll()
                        // Every other endpoint needs a valid token; finer rules use @PreAuthorize on the endpoint.
                        // ERROR 401 (empty body, from Spring Security, not GlobalExceptionHandler): no token,
                        // or an invalid/expired one. The same 401 is returned for a bad token even on the
                        // public endpoints above, because BearerTokenAuthenticationFilter checks it first.
                        .anyRequest().authenticated())
                // Activates BearerTokenAuthenticationFilter, which uses the JwtDecoder bean to verify tokens.
                // Tokens carry no role, so the default authorities mapping is enough.
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .addFilterBefore(rateLimitFilter, BearerTokenAuthenticationFilter.class); //Phu
        return http.build();
    }
}
