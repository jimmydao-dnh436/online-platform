package com.project.online_platform.user;

import java.util.UUID;

/** What another module may show about an account: never the email address. */
public record UserSummary(UUID id, String displayName, String username) {
}
