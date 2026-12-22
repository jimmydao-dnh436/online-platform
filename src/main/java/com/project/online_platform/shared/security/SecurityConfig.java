package com.project.online_platform.shared.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

import com.project.online_platform.shared.security.rbac.JwtPermissionAuthoritiesConverter;

//CORS handling
import java.util.List;
import org.springframework.security.config.Customizer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * HTTP security for the whole application: stateless authentication with bearer tokens.
 * Lives in shared because it protects the endpoints of every module.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * POST endpoints that must be reachable without an access token. Package-visible so that
     * {@link AccountStateFilter} skips exactly these routes: a client holding a revoked token must still be able
     * to log in, refresh or log out.
     */
    static final String[] PUBLIC_POST_ENDPOINTS = {
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password"
    };

    /**
     * The public catalog (FR-CRS browse): a guest may list published courses, open one by slug and list the
     * categories. Exactly these three routes are opened, never {@code /api/v1/courses/**}: every deeper route
     * (sections, lessons, instructor tools) stays protected. In a {@code PathPattern}, {@code {slug}} matches
     * ONE path segment, so {@code /api/v1/courses/abc/sections} does not match it.
     * <p>
     * Caveat for the Course module: {@code {slug}} matches ANY single segment, so a future
     * {@code GET /api/v1/courses/mine} (or {@code /drafts}) would also be public. Put such routes under another
     * prefix (the instructor tools already live under {@code /api/v1/instructor/courses}).
     * <p>
     * "Public" only means "no token required". A request that does carry a bad, forged or expired bearer token
     * is still answered 401 by {@code BearerTokenAuthenticationFilter}, which runs before the authorization
     * rules (the same behaviour as the public auth endpoints), so a client with a stale token learns it must
     * refresh instead of silently being treated as a guest.
     */
    private static final String[] PUBLIC_GET_ENDPOINTS = {
            "/api/v1/courses",
            "/api/v1/courses/{slug}",
            "/api/v1/categories"
    };

    /**
     * GET endpoints of the API documentation (Swagger UI and the OpenAPI JSON it reads). Public so the
     * documentation can be opened before logging in. They are disabled by default in {@code application.yaml} and
     * answer 404 unless the environment sets {@code SPRINGDOC_ENABLED=true}.
     */
    private static final String[] PUBLIC_DOCS_ENDPOINTS = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**"
    };

    private final RateLimitFilter rateLimitFilter;
    private final AccountStateFilter accountStateFilter;

    public SecurityConfig(RateLimitFilter rateLimitFilter, AccountStateFilter accountStateFilter) {
        this.rateLimitFilter = rateLimitFilter;
        this.accountStateFilter = accountStateFilter;
    }

    /**
     * The entry point for checking a username and password (used by LoginService only). Spring Boot builds it
     * with a {@code DaoAuthenticationProvider} that uses the application's {@code UserDetailsService} and
     * {@code PasswordEncoder} beans, so nothing is wired by hand here.
     * <p>
     * This is a different object from the one inside the filter chain below, which only verifies bearer tokens:
     * the two authenticate different credentials and are meant to be separate.
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    /**
     * Turns the {@code roles} claim of a verified token into both {@code ROLE_<name>} authorities and the
     * platform-scoped RBAC permission authorities (from {@link JwtPermissionAuthoritiesConverter}), so endpoints
     * can check {@code @PreAuthorize("hasAuthority('category:manage')")} as well as {@code hasRole('ADMIN')}.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter(
            JwtPermissionAuthoritiesConverter jwtPermissionAuthoritiesConverter) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwtPermissionAuthoritiesConverter);
        return converter;
    }

    /**
     * A {@code Filter} bean is also registered by Spring Boot in the servlet container, outside the security
     * chain. The rate limiter belongs inside the chain (see below), so the automatic registration is turned off.
     */
    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter filter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    /** Same reason as for the rate limiter: the account check belongs inside the security chain only. */
    @Bean
    FilterRegistrationBean<AccountStateFilter> accountStateFilterRegistration(AccountStateFilter filter) {
        FilterRegistrationBean<AccountStateFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:http://localhost:5173}") List<String> allowedOrigins) {
        List<String> origins = allowedOrigins.stream()
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        http
                .cors(Customizer.withDefaults())
                // Tokens travel in a header, not in cookies, so there is no session for CSRF to attack.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // 403 from @PreAuthorize gets a Problem Details body with code ACCESS_DENIED instead of an empty
                // one. 401 is untouched: it still comes from the bearer-token entry point.
                .exceptionHandling(handling -> handling.accessDeniedHandler(new ProblemAccessDeniedHandler()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_DOCS_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET_ENDPOINTS).permitAll()
                        // Spring forwards unhandled errors to /error; blocking it would hide the real status.
                        .requestMatchers("/error").permitAll()
                        // Defence in depth for the whole administration area: every endpoint under it is for the
                        // platform ADMIN role, even if a future endpoint forgets its @PreAuthorize. Finer permission
                        // checks (for example category:manage) still apply on top of this rule.
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        // Every other endpoint needs a valid token; finer rules use @PreAuthorize on the endpoint.
                        // ERROR 401 (empty body, from Spring Security, not ApiExceptionHandler): no token,
                        // or an invalid/expired one. The same 401 is returned for a bad token even on the
                        // public endpoints above, because BearerTokenAuthenticationFilter checks it first.
                        .anyRequest().authenticated())
                // Activates BearerTokenAuthenticationFilter, which uses the JwtDecoder bean to verify tokens
                // and the converter above to read the roles.
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                // Runs before token verification, so that attempts are counted even when the token is bad.
                .addFilterBefore(rateLimitFilter, BearerTokenAuthenticationFilter.class)
                // Runs once the token is verified and the Authentication is in the SecurityContext: rejects a
                // valid signature whose account was locked, deleted or had its session version bumped.
                .addFilterAfter(accountStateFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }
}
