package com.project.online_platform.shared.security;

/**
 * What the per-request token check needs to know about an account.
 *
 * @param locked      {@code true} when the account is locked by an administrator
 * @param authVersion the account's current session version; an access token is valid only while its {@code ver}
 *                    claim equals it
 */
public record AccountSession(boolean locked, int authVersion) {
}
