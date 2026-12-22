import AuthCard from "../../components/AuthCard";
import { useEffect, useState } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import { MAIN_ID } from "../../mainId";
import { useAuth } from "../../useAuth";
import { errorMessage } from "../../services/errors";
import AuthField from "./AuthField";
import { LOGIN_NOTICES, readLoginState } from "./loginNotice";

// Only same-origin absolute paths are accepted as a post-login target, so a crafted `from`
// can never send the user to another site (open redirect).
const safeFrom = (value: unknown): string | null =>
  typeof value === "string" &&
  value.startsWith("/") &&
  !value.startsWith("//") &&
  !value.startsWith("/auth/")
    ? value
    : null;

const LINK = "text-blue-700 underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded";

const LogIn = () => {
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const { login, isAuthenticated, isOfflineSession, isAdmin, isLoading, clearSessionEnd } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  // RequireAuth stores the page the visitor wanted (and why they were sent here) in navigation
  // state; go back there after login and explain the redirect.
  const state = readLoginState(location.state);
  const from = safeFrom(state.from);

  // The reason travels in the navigation state, so the context flag has done its job once this
  // page is shown. Clearing it keeps a later guest visit to a protected page from repeating it.
  useEffect(() => {
    clearSessionEnd();
  }, [clearSessionEnd]);

  const submit = async () => {
    setError("");
    setSubmitting(true);

    try {
      const profile = await login(identifier, password);
      navigate(from ?? (profile.platformRole === "ADMIN" ? "/admin" : "/learn"), {
        replace: true,
      });
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  // Someone who is already signed in has no use for the form; an offline session still has to log in.
  if (!isLoading && isAuthenticated && !isOfflineSession) {
    return <Navigate to={from ?? (isAdmin ? "/admin" : "/learn")} replace />;
  }

  return (
    <main id={MAIN_ID} tabIndex={-1} className="min-h-screen w-full bg-background flex justify-center px-4 focus:outline-none">
      <div className="mx-auto mt-16 w-full max-w-md sm:mt-40">
        <AuthCard title="Welcome Back! 👋">
          <form
            className="mt-6 flex flex-col gap-4"
            onSubmit={(e) => {
              e.preventDefault();
              void submit();
            }}
          >
            {state.notice && (
              <p role="status" className="text-amber-800 text-sm">{LOGIN_NOTICES[state.notice]}</p>
            )}
            <AuthField
              id="identifier"
              label="Username or email"
              type="text"
              autoComplete="username"
              placeholder="JohnDoe2006"
              value={identifier}
              onChange={(e) => setIdentifier(e.target.value)}
              aria-invalid={error ? true : undefined}
              aria-describedby={error ? "login-error" : undefined}
            />
            <AuthField
              id="password"
              label="Password"
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              aria-invalid={error ? true : undefined}
              aria-describedby={error ? "login-error" : undefined}
            />

            {error && (
              <p id="login-error" role="alert" className="text-red-600 text-sm">{error}</p>
            )}

            <button
              type="submit"
              disabled={submitting}
              className="bg-blue-600 text-white rounded-lg p-3 mt-3 hover:bg-blue-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2 disabled:opacity-60"
            >
              Log in
            </button>
          </form>

          {/* After the submit button on purpose: keyboard users tab identifier, password, submit. */}
          <div className="mt-4 flex flex-col items-center gap-2 text-sm">
            <Link to="/auth/forgot-password" className={LINK}>Forgot password?</Link>
            <Link to="/auth/register" className={LINK}>Create account</Link>
            <Link to="/" className={LINK}>Back to home</Link>
          </div>
        </AuthCard>
      </div>
    </main>
  );
};

export default LogIn;
