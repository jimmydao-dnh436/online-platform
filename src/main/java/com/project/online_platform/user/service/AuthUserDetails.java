package com.project.online_platform.user.service;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.project.online_platform.user.model.PlatformRole;

/**
 * What Spring Security knows about an account during login: the data it needs to check a password, plus the
 * user id, which the standard {@code User} class has no place for but the access token's {@code sub} claim needs.
 * <p>
 * The account-state flags ({@code isAccountNonLocked} and friends) keep their default of {@code true} on purpose.
 * Spring checks them <em>before</em> the password, so a locked account would be revealed to anyone who merely
 * knows the username. {@code LoginService} checks {@link #locked()} after the password instead.
 * {@code authVersion} is the account's session version, copied into the issued access token.
 */
record AuthUserDetails(UUID id, String email, String passwordHash, PlatformRole role, boolean locked,
                       int authVersion)
        implements UserDetails {

    /** Prefix Spring expects for roles, so that {@code hasRole('ADMIN')} matches the authority {@code ROLE_ADMIN}. */
    private static final String ROLE_PREFIX = "ROLE_";

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(ROLE_PREFIX + role.name()));
    }

    /** Leaves the password hash out so that logging an authentication can never leak it. */
    @Override
    public String toString() {
        return "AuthUserDetails[id=" + id + ", email=" + email + ", role=" + role + ", locked=" + locked + ", authVersion=" + authVersion + "]";
    }
}
