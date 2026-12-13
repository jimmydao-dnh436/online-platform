import { apiJson } from "./api";

/**
 * Changes the password of the signed-in user (PUT /auth/me/password, 204). On success the backend
 * revokes every session of the account, this one included, so the caller must end the local session.
 * Errors: 401 INVALID_CREDENTIALS (wrong current password), 400 SAME_PASSWORD, 400 VALIDATION_ERROR.
 */
export const changePassword = (
  currentPassword: string,
  newPassword: string,
): Promise<void> =>
  apiJson<void>("/auth/me/password", {
    method: "PUT",
    json: { currentPassword, newPassword },
  });
