package com.project.online_platform.shared.security.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** What a verified token becomes in Spring Security: role authorities plus PLATFORM permission authorities. */
class JwtPermissionAuthoritiesConverterTest {

    private final JwtPermissionAuthoritiesConverter converter =
            new JwtPermissionAuthoritiesConverter(RbacTestPolicies.seededPolicy());

    private static Jwt tokenWith(Map<String, Object> claims) {
        return Jwt.withTokenValue("test-token").header("alg", "HS256").subject("user")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).claims(c -> c.putAll(claims)).build();
    }

    private Set<String> authoritiesOf(Map<String, Object> claims) {
        Collection<GrantedAuthority> authorities = converter.convert(tokenWith(claims));
        return authorities.stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    @Test
    void aUserTokenGetsTheRoleAuthorityAndTheAccountPermissions() {
        Set<String> authorities = authoritiesOf(Map.of("roles", List.of("USER")));

        assertEquals(Set.of("ROLE_USER", "course:create", "enrolment:self"), authorities);
    }

    @Test
    void anAdminTokenAlsoGetsTheAdministratorPermissions() {
        Set<String> authorities = authoritiesOf(Map.of("roles", List.of("ADMIN")));

        assertEquals(Set.of("ROLE_ADMIN", "course:create", "enrolment:self", "category:manage", "course:moderate"),
                authorities);
    }

    @Test
    void aUserTokenDoesNotGetAdministratorPermissions() {
        Set<String> authorities = authoritiesOf(Map.of("roles", List.of("USER")));

        assertFalse(authorities.contains("category:manage"));
        assertFalse(authorities.contains("course:moderate"));
    }

    @Test
    void coursePermissionsAreNeverExposedAsAuthorities() {
        Set<String> authorities = authoritiesOf(Map.of("roles", List.of("ADMIN", "USER")));

        for (Permission permission : Permission.values()) {
            if (permission.scope() == RbacScope.COURSE) {
                assertFalse(authorities.contains(permission.code()), permission.code());
            }
        }
    }

    @Test
    void aCourseRoleNameInTheClaimAddsNeitherPermissionNorRoleAuthority() {
        // The claim carries platform roles only; an unexpected COURSE_ADMIN entry must not grant permissions or ROLE_COURSE_ADMIN.
        Set<String> authorities = authoritiesOf(Map.of("roles", java.util.Arrays.asList("USER", "COURSE_ADMIN", null, " ")));

        assertEquals(Set.of("ROLE_USER", "course:create", "enrolment:self"), authorities);
    }

    @Test
    void aTokenWithoutARolesClaimStillGetsTheAccountPermissions() {
        Set<String> authorities = authoritiesOf(Map.of());

        assertEquals(Set.of("course:create", "enrolment:self"), authorities);
    }

    @Test
    void aRepeatedRoleDoesNotRepeatAnAuthority() {
        Collection<GrantedAuthority> authorities =
                converter.convert(tokenWith(Map.of("roles", List.of("ADMIN", "ADMIN"))));

        assertEquals(authorities.size(), authorities.stream().map(GrantedAuthority::getAuthority).distinct().count());
        assertTrue(authorities.stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
    }

    @Test
    void theClaimNameIsConfigurable() {
        JwtPermissionAuthoritiesConverter other =
                new JwtPermissionAuthoritiesConverter(RbacTestPolicies.seededPolicy(), "platform_roles");

        Set<String> authorities = other.convert(tokenWith(Map.of("platform_roles", List.of("ADMIN"))))
                .stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());

        assertTrue(authorities.contains("ROLE_ADMIN"));
        assertTrue(authorities.contains("category:manage"));
    }
}
