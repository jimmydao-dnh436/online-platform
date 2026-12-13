package com.project.online_platform.shared.security.rbac;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Turns the claims of a verified access token into Spring Security authorities, so a platform-wide endpoint can be
 * guarded with {@code @PreAuthorize("hasAuthority('category:manage')")} instead of testing a role name.
 * <p>
 * Two kinds of authority are produced:
 * <ul>
 * <li>{@code ROLE_<name>} for every entry of the {@code roles} claim (for example {@code ROLE_ADMIN}), exactly what
 * the existing {@code hasRole('ADMIN')} checks rely on;</li>
 * <li>the {@link Permission#code() code} of every PLATFORM permission held by the caller's platform roles: ACCOUNT
 * (every authenticated token) plus ADMIN when the claim contains {@code ADMIN}. Which permission each role holds
 * comes from {@link AccessPolicy}, i.e. from the {@code role_permissions} table.</li>
 * </ul>
 * COURSE permissions are not exposed as authorities, because they depend on the course in the request and are
 * checked in the service with {@code CourseApi.courseRolesOf}.
 * <p>
 * Wiring (done in {@code SecurityConfig}, which this module does not own): an instance is passed to
 * {@code JwtAuthenticationConverter.setJwtGrantedAuthoritiesConverter(...)}. Go equivalent: the step of an auth
 * middleware that fills the request context with the caller's grants after the JWT signature is verified.
 */
public class JwtPermissionAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    /** Name of the claim that lists the platform roles; same value as {@code JwtUtils.ROLES_CLAIM}. */
    public static final String DEFAULT_ROLES_CLAIM = "roles";

    private static final String ROLE_PREFIX = "ROLE_";

    private final AccessPolicy policy;
    private final String rolesClaim;

    public JwtPermissionAuthoritiesConverter(AccessPolicy policy) {
        this(policy, DEFAULT_ROLES_CLAIM);
    }

    public JwtPermissionAuthoritiesConverter(AccessPolicy policy, String rolesClaim) {
        this.policy = Objects.requireNonNull(policy, "policy");
        if (rolesClaim == null || rolesClaim.isBlank()) {
            throw new IllegalArgumentException("rolesClaim must not be blank");
        }
        this.rolesClaim = rolesClaim;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        List<String> claimed = jwt.getClaimAsStringList(rolesClaim);
        List<String> names = claimed == null ? List.of() : claimed;

        // Insertion-ordered and de-duplicated, so the result is stable for tests and logs.
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        EnumSet<RoleCode> platformRoles = EnumSet.of(RoleCode.ACCOUNT);
        for (String name : names) {
            if (name == null || name.isBlank()) {
                continue;
            }
            // A COURSE-scope RoleCode name in the platform roles claim is ignored completely so it neither grants
            // permissions nor emits a global ROLE_<courseRole> authority. USER is not in RoleCode (ACCOUNT covers it),
            // so matched is null and ROLE_USER is emitted as before.
            RoleCode matched = RoleCode.fromCode(name).orElse(null);
            if (matched != null && matched.scope() != RbacScope.PLATFORM) {
                continue;
            }
            authorities.add(new SimpleGrantedAuthority(ROLE_PREFIX + name));
            if (matched != null) {
                platformRoles.add(matched);
            }
        }
        for (Permission permission : policy.permissionsOf(platformRoles)) {
            authorities.add(new SimpleGrantedAuthority(permission.code()));
        }
        return new ArrayList<>(authorities);
    }
}
