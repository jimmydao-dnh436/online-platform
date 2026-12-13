import { useEffect, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { resetPassword } from "../../services/authService";
import { ApiError, errorMessage } from "../../services/errors";
import AuthField from "./AuthField";
import AuthPage from "./AuthPage";
import type { LoginState } from "./loginNotice";
import { PASSWORD_HINT, validateNewPassword } from "./passwordRules";

const LINK = "text-blue-700 underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded";

// Sets a new password with the single-use token from the reset e-mail (`?token=...`).
const ResetPassword = () => {
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();

  // The token is a credential: keep it in state and take it out of the address bar, so it does not
  // linger in the browser history, a copied URL or a Referer header.
  const [urlToken] = useState(() => params.get("token") ?? "");
  useEffect(() => {
    if (params.has("token")) {
      const next = new URLSearchParams(params);
      next.delete("token");
      setParams(next, { replace: true });
    }
  }, [params, setParams]);

  const [typedToken, setTypedToken] = useState("");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const token = urlToken || typedToken.trim();

  const submit = async () => {
    const found: Record<string, string> = {};
    if (!token) found.token = "Enter the reset token from the e-mail.";
    const passwordProblem = validateNewPassword(password);
    if (passwordProblem) found.password = passwordProblem;
    else if (password !== confirm) found.confirm = "The two passwords do not match.";
    setErrors(found);
    setFormError("");
    if (Object.keys(found).length > 0) return;

    setSubmitting(true);
    try {
      await resetPassword(token, password);
      const state: LoginState = { notice: "password-reset" };
      navigate("/auth/login", { replace: true, state });
    } catch (err) {
      if (err instanceof ApiError && err.code === "INVALID_RESET_TOKEN") {
        setFormError("This reset link is invalid, expired or already used. Request a new one.");
      } else if (err instanceof ApiError && Object.keys(err.fieldErrors).length > 0) {
        setErrors({ password: err.fieldErrors.newPassword ?? err.fieldErrors.password ?? errorMessage(err) });
      } else {
        setFormError(errorMessage(err));
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AuthPage title="Choose a new password">
      <form
        className="mt-6 flex flex-col gap-4"
        onSubmit={(e) => {
          e.preventDefault();
          void submit();
        }}
      >
        {!urlToken && (
          <AuthField id="token" label="Reset token" type="text" autoComplete="off" spellCheck={false}
            value={typedToken} onChange={(e) => setTypedToken(e.target.value)} error={errors.token} />
        )}
        <AuthField id="password" label="New password" type="password" autoComplete="new-password" hint={PASSWORD_HINT}
          value={password} onChange={(e) => setPassword(e.target.value)} error={errors.password} />
        <AuthField id="confirm" label="Confirm new password" type="password" autoComplete="new-password"
          value={confirm} onChange={(e) => setConfirm(e.target.value)} error={errors.confirm} />
        {formError && <p role="alert" className="text-red-600 text-sm">{formError}</p>}
        <button
          type="submit"
          disabled={submitting}
          className="bg-blue-600 text-white rounded-lg p-3 mt-3 hover:bg-blue-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2 disabled:opacity-60"
        >
          Reset password
        </button>
      </form>
      <div className="mt-4 flex flex-col items-center gap-2 text-sm">
        <Link to="/auth/forgot-password" className={LINK}>Request a new link</Link>
        <Link to="/auth/login" className={LINK}>Back to log in</Link>
      </div>
    </AuthPage>
  );
};

export default ResetPassword;
