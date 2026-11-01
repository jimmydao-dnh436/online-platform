package com.project.online_platform.user.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.ProfileResponse;
import com.project.online_platform.user.repository.UserRepository;

/** Use case: show the profile of the logged-in user (UC-ACC-04). */
@Service
public class ProfileService {

    private final UserRepository users;

    public ProfileService(UserRepository users) {
        this.users = users;
    }

    /**
     * Reads the account from the database on every call, so the answer is always current even though the
     * access token was issued earlier. A locked account is still returned, with its status.
     *
     * @throws com.project.online_platform.pkg.exception.ApiException {@code 404 USER_NOT_FOUND} when the account
     *         was deleted after the token was issued (soft-deleted rows are invisible to the repository)
     */
    @Transactional(readOnly = true)
    public ProfileResponse getProfile(UUID userId) {
        return users.findById(userId)
                .map(ProfileResponse::from)
                // ERROR 404 USER_NOT_FOUND
                .orElseThrow(AuthErrors::userNotFound);
    }
}
