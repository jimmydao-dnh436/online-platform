package com.project.online_platform.shared.security.rbac;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Wires the RBAC core. Both beans are singletons created eagerly, so the tables are read once and a mismatch with
 * the enums aborts the application start (Go equivalent: {@code main} panics on a bad config before it calls
 * {@code ListenAndServe}).
 * <p>
 * Spring Boot makes the {@link JdbcTemplate} wait for Flyway, so the registry always sees the migrated tables.
 */
@Configuration(proxyBeanMethods = false)
class RbacConfiguration {

    @Bean
    RolePermissionRegistry rolePermissionRegistry(JdbcTemplate jdbc) {
        return RolePermissionRegistry.fromTables(new RbacTablesReader(jdbc).read());
    }

    @Bean
    AccessPolicy accessPolicy(RolePermissionRegistry registry) {
        return new AccessPolicy(registry);
    }

    @Bean
    JwtPermissionAuthoritiesConverter jwtPermissionAuthoritiesConverter(AccessPolicy policy) {
        return new JwtPermissionAuthoritiesConverter(policy);
    }
}
