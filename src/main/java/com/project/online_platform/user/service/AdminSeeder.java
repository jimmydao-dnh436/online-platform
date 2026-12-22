package com.project.online_platform.user.service;

import java.util.Optional;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Creates the first Administrator at startup from environment variables. Administrators are never created
 * through the API (BR-ACC-04): the operators of the platform provision them.
 * <p>
 * Idempotent: it does nothing when the account already exists, so restarting the application is safe, and it
 * does nothing when the variables are not set (tests, developer machines). It runs before any user can log in
 * as that account, because the account has to exist for the login to succeed.
 */
@Component
class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String username;
    private final String password;

    AdminSeeder(UserRepository users, PasswordEncoder passwordEncoder,
            @Value("${app.admin.email:}") String email,
            @Value("${app.admin.username:}") String username,
            @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.username = username;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() || username.isBlank() || password.isBlank()) {
            log.info("Admin seed skipped: app.admin.* is not configured");
            return;
        }
        Optional<UserEntity> byEmail = users.findByEmail(email);
        Optional<UserEntity> byUsername = users.findByUsernameCaseInsensitive(username);
        if (byEmail.isPresent() || byUsername.isPresent()) {
            if (Stream.concat(byEmail.stream(), byUsername.stream())
                    .anyMatch(user -> user.getPlatformRole() != PlatformRole.ADMIN)) {
                // Somebody registered the configured name: the platform may have no administrator at all.
                log.warn("Admin seed skipped: the configured e-mail or username belongs to an account that is not "
                        + "an administrator");
            } else {
                log.info("Admin seed skipped: the account already exists");
            }
            return;
        }
        UserEntity admin = new UserEntity();
        admin.setUsername(username);
        admin.setEmail(email);
        admin.setDisplayName("Administrator");
        // The raw password never reaches the database or the log.
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setPlatformRole(PlatformRole.ADMIN);
        users.save(admin);
        log.info("Admin account created");
    }
}
