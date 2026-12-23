import AuthCard from "../../components/AuthCard";
import { GraduationCap, ShieldCheck } from "lucide-react";
import { useEffect, useState } from "react";
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from "react-router-dom";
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

// The two ways in. The choice only selects the form and the page opened afterwards: what an account may do is
// decided by its role on the server.
const CHOICES = [
  { key: "learner", label: "Learner", description: "Study courses, or teach your own.", heading: "Learner log in", icon: GraduationCap },
  { key: "admin", label: "Administrator", description: "Manage users, courses and reports.", heading: "Administrator log in", icon: ShieldCheck },
] as const;

const LogIn = () => {
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const { login, isAuthenticated, isOfflineSession, isAdmin, isLoading, clearSessionEnd } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  // The chosen way in lives in the URL (?as=), so the browser's Back button returns to the two choices.
  const [params, setParams] = useSearchParams();
  const choice = CHOICES.find((item) => item.key === params.get("as"));

  // RequireAuth stores the page the visitor wanted (and why they were sent here) in navigation
  // state; go back there after login and explain the redirect.
  const state = readLoginState(location.state);
  const from = safeFrom(state.from);
  const asAdmin = choice?.key === "admin";
  const destination = asAdmin ? (from?.startsWith("/admin") ? from : "/admin") : (from ?? "/learn");

  // The reason travels in the navigation state, so the context flag has done its job once this
  // page is shown. Clearing it keeps a later guest visit to a protected page from repeating it.
  useEffect(() => {
    clearSessionEnd();
  }, [clearSessionEnd]);

  // The navigation state (where to return, why the visitor is here) must survive switching screens.
  const choose = (key: string) => {
    setError("");
    setPassword("");
    setParams({ as: key }, { state: location.state });
  };

  const submit = async () => {
    setError("");
    setSubmitting(true);

    try {
      await login(identifier, password, { adminOnly: asAdmin });
      // `submitting` stays true: the redirect below must keep using the chosen destination.
      navigate(destination, { replace: true });
    } catch (err) {
      setError(errorMessage(err));
      setSubmitting(false);
    }
  };

  // Someone who is already signed in has no use for the form; an offline session still has to log in.
  if (!isLoading && isAuthenticated && !isOfflineSession) {
    return <Navigate to={submitting ? destination : (from ?? (isAdmin ? "/admin" : "/learn"))} replace />;
  }

  return (
    <main id={MAIN_ID} tabIndex={-1} className="min-h-screen w-full bg-background flex justify-center px-4 focus:outline-none">
      <div className="mx-auto mt-16 w-full max-w-md sm:mt-40">
        <AuthCard title={choice ? choice.heading : "Welcome back"} description={choice ? undefined : "Choose how you want to sign in."}>
          {state.notice && (
            <p role="status" className="mt-4 text-amber-800 text-sm">{LOGIN_NOTICES[state.notice]}</p>
          )}
          {!choice ? (
            <>
              <div className="mt-6 grid gap-3 sm:grid-cols-2">
                {CHOICES.map(({ key, label, description, icon: Icon }) => (
                  <button
                    key={key}
                    type="button"
                    onClick={() => choose(key)}
                    className="flex flex-col items-center gap-2 rounded-xl border border-gray-300 p-5 text-center hover:border-blue-700 hover:bg-blue-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
                  >
                    <Icon size={32} aria-hidden="true" className="text-blue-700" />
                    <span className="text-lg font-bold">{label}</span>
                    <span className="text-sm text-gray-600">{description}</span>
                  </button>
                ))}
              </div>
              <div className="mt-6 flex flex-col items-center gap-2 text-sm">
                <Link to="/auth/register" className={LINK}>Create account</Link>
                <Link to="/" className={LINK}>Back to home</Link>
              </div>
            </>
          ) : (
            <>
              <form
                className="mt-6 flex flex-col gap-4"
                onSubmit={(e) => {
                  e.preventDefault();
                  void submit();
                }}
              >
                <AuthField
                  id="identifier"
                  label="Username or email"
                  type="text"
                  autoFocus
                  autoComplete="username"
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
                  className="bg-blue-700 text-white rounded-lg p-3 mt-3 hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2 disabled:opacity-60"
                >
                  Log in
                </button>
              </form>

              {/* After the submit button on purpose: keyboard users tab identifier, password, submit. */}
              <div className="mt-4 flex flex-col items-center gap-2 text-sm">
                <Link to="/auth/forgot-password" className={LINK}>Forgot password?</Link>
                {!asAdmin && <Link to="/auth/register" className={LINK}>Create account</Link>}
                <Link to={{ search: "" }} state={location.state} className={LINK}>Choose another account type</Link>
              </div>
            </>
          )}
        </AuthCard>
      </div>
    </main>
  );
};

export default LogIn;
