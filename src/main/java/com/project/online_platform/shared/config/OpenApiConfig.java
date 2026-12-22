package com.project.online_platform.shared.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Metadata of the generated API documentation (Swagger UI at {@code /swagger-ui.html}).
 * <p>
 * The {@code bearerAuth} scheme adds the "Authorize" button: paste the {@code accessToken} returned by
 * login and Swagger UI sends it as {@code Authorization: Bearer ...} on the endpoints that name this scheme.
 * Endpoints that do not name it (register, login, refresh, logout) are called without the header, which
 * matters because an expired token on a public endpoint would be rejected with 401.
 */
@Configuration
@OpenAPIDefinition(info = @Info(title = "LearnAnywhere API", version = "v1",
        description = "Online learning platform with offline access (PWA)"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
