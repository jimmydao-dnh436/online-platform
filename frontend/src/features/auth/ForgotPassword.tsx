import { useState } from "react";
import { Link } from "react-router-dom";
import { forgotPassword } from "../../services/authService";
import { ApiError, errorMessage } from "../../services/errors";
import AuthField from "./AuthField";
import AuthPage from "./AuthPage";

const LINK = "text-blue-700 underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded";

// Asks for reset instructions. The backend answers 202 for every well-formed address, so the page
// shows the same neutral sentence whether or not an account exists (no account probing).
const ForgotPassword = () => {
  const [email, setEmail] = useState("");
  const [fieldError, setFieldError] = useState<string>();
  const [formError, setFormError] = useState("");
  const [sent, setSent] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const submit = async () => {
    setFieldError(undefined);
    setFormError("");
    setSubmitting(true);
    try {
      await forgotPassword(email.trim());
      setSent(true);
    } catch (err) {
      if (err instanceof ApiError && err.fieldErrors.email) setFieldError(err.fieldErrors.email);
      else setFormError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AuthPage title="Forgot your password?" description="Enter your account email and we will send reset instructions.">
      {sent ? (
        <p role="status" className="mt-6 text-center text-green-700">
          If the email exists, instructions were sent.
        </p>
      ) : (
        <form
          className="mt-6 flex flex-col gap-4"
          onSubmit={(e) => {
            e.preventDefault();
            void submit();
          }}
        >
          <AuthField id="email" label="Email" type="email" autoComplete="email" placeholder="name@example.com"
            value={email} onChange={(e) => setEmail(e.target.value)} error={fieldError} />
          {formError && <p role="alert" className="text-red-600 text-sm">{formError}</p>}
          <button
            type="submit"
            disabled={submitting}
            className="bg-blue-600 text-white rounded-lg p-3 mt-3 hover:bg-blue-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2 disabled:opacity-60"
          >
            Send instructions
          </button>
        </form>
      )}
      <div className="mt-4 flex flex-col items-center gap-2 text-sm">
        <Link to="/auth/reset-password" className={LINK}>I already have a reset token</Link>
        <Link to="/auth/login" className={LINK}>Back to log in</Link>
      </div>
    </AuthPage>
  );
};

export default ForgotPassword;
