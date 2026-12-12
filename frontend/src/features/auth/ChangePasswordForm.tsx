import { useState } from "react";
import { changePassword } from "../../services/accountService";
import { ApiError, errorMessage } from "../../services/errors";
import { useAuth } from "../../useAuth";
import AuthField from "./AuthField";
import { PASSWORD_HINT, validateNewPassword } from "./passwordRules";

// PUT /auth/me/password. The backend revokes every session of the account on success (this tab
// included), so on success the local session is ended and the login page explains why.
const ChangePasswordForm = () => {
  const { terminateSession } = useAuth();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [confirm, setConfirm] = useState("");
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const submit = async () => {
    const found: Record<string, string> = {};
    if (!current) found.currentPassword = "Enter your current password.";
    const problem = validateNewPassword(next);
    if (problem) found.newPassword = problem;
    else if (next === current) found.newPassword = "The new password must differ from the current one.";
    else if (next !== confirm) found.confirm = "The two passwords do not match.";
    setErrors(found);
    setFormError("");
    if (Object.keys(found).length > 0) return;

    setSubmitting(true);
    try {
      await changePassword(current, next);
      // RequireAuth redirects to the login page once the user is cleared; the form unmounts with it.
      await terminateSession("password-changed");
    } catch (err) {
      if (err instanceof ApiError && err.code === "INVALID_CREDENTIALS") {
        setErrors({ currentPassword: "The current password is incorrect." });
      } else if (err instanceof ApiError && err.code === "SAME_PASSWORD") {
        setErrors({ newPassword: "The new password must differ from the current one." });
      } else if (err instanceof ApiError && Object.keys(err.fieldErrors).length > 0) {
        setErrors({ newPassword: err.fieldErrors.newPassword ?? errorMessage(err) });
      } else {
        setFormError(errorMessage(err));
      }
      setSubmitting(false);
    }
  };

  return (
    <form
      className="mt-4 flex max-w-md flex-col gap-4"
      onSubmit={(e) => {
        e.preventDefault();
        void submit();
      }}
    >
      <AuthField id="current-password" label="Current password" type="password" autoComplete="current-password"
        value={current} onChange={(e) => setCurrent(e.target.value)} error={errors.currentPassword} />
      <AuthField id="new-password" label="New password" type="password" autoComplete="new-password" hint={PASSWORD_HINT}
        value={next} onChange={(e) => setNext(e.target.value)} error={errors.newPassword} />
      <AuthField id="confirm-password" label="Confirm new password" type="password" autoComplete="new-password"
        value={confirm} onChange={(e) => setConfirm(e.target.value)} error={errors.confirm} />
      {formError && <p role="alert" className="text-red-600 text-sm">{formError}</p>}
      <p className="text-sm text-gray-700">You will be logged out everywhere and must log in with the new password.</p>
      <button
        type="submit"
        disabled={submitting}
        className="w-fit rounded-lg bg-blue-700 px-5 py-2.5 text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2 disabled:opacity-60"
      >
        Change password
      </button>
    </form>
  );
};

export default ChangePasswordForm;
