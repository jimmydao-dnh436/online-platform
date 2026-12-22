package com.project.online_platform.user.service;

import java.util.Optional;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Tells Spring Security how to load an account from our database. Spring's {@code DaoAuthenticationProvider}
 * calls it during login, then compares the password itself.
 */
@Service
class AuthUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    AuthUserDetailsService(UserRepository users) {
        this.users = users;
    }

    /**
     * @param identifier a username (case-insensitive) or, when it contains {@code @}, an email (exact match);
     *                   the interface calls the parameter "username", but it is whatever the user typed
     * @throws UsernameNotFoundException when no live account matches; Spring turns it into
     *         {@code BadCredentialsException}, so callers cannot tell it apart from a wrong password
     */
    @Override
    public UserDetails loadUserByUsername(String identifier) {
        UserEntity user = findByIdentifier(users, identifier)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown identifier"));
        return new AuthUserDetails(user.getId(), user.getEmail(), user.getPasswordHash(),
                user.getPlatformRole(), user.getStatus() == AccountStatus.LOCKED, user.getAuthVersion());
    }

    /** An {@code @} can only appear in an email, because usernames may not contain it. */
    static Optional<UserEntity> findByIdentifier(UserRepository users, String identifier) {
        return identifier.contains("@")
                ? users.findByEmail(identifier)
                : users.findByUsernameCaseInsensitive(identifier);
    }
}
