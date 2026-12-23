import AuthCard from "../../components/AuthCard"
import { useState } from "react";
import { Link, NavLink } from "react-router-dom";
import { MAIN_ID } from "../../mainId";
import { register } from "../../services/authService";
import { ApiError, errorMessage } from "../../services/errors";
import AuthField from "./AuthField";
import { PASSWORD_HINT, validateNewPassword } from "./passwordRules";

const Register = () => {
    const [username, setUsername] = useState("");
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [displayName, setDisplayName] = useState("");
    // Per-field messages from the backend `errors` map (VALIDATION_ERROR, duplicate username/email).
    const [errors, setErrors] = useState<Record<string, string>>({});
    // Anything that is not tied to one field: network failure, 429, 5xx.
    const [formError, setFormError] = useState("");
    const [successMessage, setSuccessMessage] = useState("");
    const [submitting, setSubmitting] = useState(false);

    const submit = async () => {
        setSuccessMessage("");
        setErrors({});
        setFormError("");
        // Checked here so the person reads the rule in plain words; the server still has the last say.
        const passwordProblem = validateNewPassword(password);
        if (passwordProblem) { setErrors({ password: passwordProblem }); return; }
        setSubmitting(true);
        try {
            await register({ username, email, password, displayName });
            setSuccessMessage("Registration successful!");
        } catch (err) {
            if (err instanceof ApiError && Object.keys(err.fieldErrors).length > 0) {
                setErrors(err.fieldErrors);
            } else if (err instanceof ApiError && err.code === "USERNAME_ALREADY_EXISTS") {
                setErrors({ username: err.detail });
            } else if (err instanceof ApiError && err.code === "EMAIL_ALREADY_EXISTS") {
                setErrors({ email: err.detail });
            } else {
                setFormError(errorMessage(err));
            }
        } finally {
            setSubmitting(false);
        }
    };

    const link = "text-blue-700 underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded";

    return (
        <main id={MAIN_ID} tabIndex={-1} className="min-h-screen w-full bg-background flex justify-center px-4 focus:outline-none">
            <div className="mx-auto mt-16 w-full max-w-md pb-10 sm:mt-40">
                <AuthCard title="Create account">
                    <form className="mt-6 flex flex-col gap-4" onSubmit={(e)=>{e.preventDefault(); void submit();}}>
                        <AuthField id="username" label="Username" type="text" autoComplete="username" placeholder="e.g. jordan.lee"
                            value={username} onChange={(e) => setUsername(e.target.value)} error={errors.username} />
                        <AuthField id="displayname" label="Display name" type="text" autoComplete="name" placeholder="e.g. Jordan Lee"
                            value={displayName} onChange={(e) => setDisplayName(e.target.value)} error={errors.displayName} />
                        <AuthField id="email" label="Email" type="email" autoComplete="email" placeholder="name@example.com"
                            value={email} onChange={(e) => setEmail(e.target.value)} error={errors.email} />
                        <AuthField id="password" label="Password" type="password" autoComplete="new-password"
                            value={password} onChange={(e) => setPassword(e.target.value)} error={errors.password} hint={PASSWORD_HINT} />

                        {formError && (<p role="alert" className="text-red-600 text-sm">{formError}</p>)}

                        {successMessage ? (
                            <div className="flex flex-col gap-3 mt-3">
                                <p role="status" className="text-green-700 text-center">{successMessage}</p>
                                <NavLink to="/auth/login" className="bg-blue-700 text-white rounded-lg p-3 text-center cursor-pointer hover:bg-blue-800">
                                    Go to log in
                                </NavLink>
                            </div>
                        ) : (
                            <button type="submit" disabled={submitting} className="bg-blue-700 text-white rounded-lg p-3 mt-3 cursor-pointer hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2 disabled:opacity-60">
                                Create account
                            </button>
                        )}
                    </form>

                    {/* Always offered, not only after success: an existing user should not have to hunt for it. */}
                    <div className="mt-4 flex flex-col items-center gap-2 text-sm">
                        <p>Already have an account? <Link to="/auth/login" className={link}>Log in</Link></p>
                        <Link to="/" className={link}>Back to home</Link>
                    </div>
                </AuthCard>
            </div>
        </main>
    );
};

export default Register;
