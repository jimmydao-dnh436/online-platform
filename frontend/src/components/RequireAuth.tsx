import { Navigate, Outlet, useLocation } from "react-router-dom";
import type { LoginState } from "../features/auth/loginNotice";
import { useAuth } from "../useAuth";
import Spinner from "./ui/Spinner";

// Route guard (like auth middleware in Go): renders the nested routes only for a logged-in user.
// A guest is sent to the login page together with the page they asked for, so LogIn can return
// them there after a successful login.
//
// This is also the only place that reacts to a session that ended during use: the reason travels
// in the navigation state and the login page clears the flag once it has shown it. Visitors on
// public pages are never redirected; they keep browsing as guests.
const RequireAuth = () => {
  const { isAuthenticated, isLoading, sessionEnd } = useAuth();
  const location = useLocation();

  // Wait for the stored session to be restored; redirecting now would bounce logged-in users.
  if (isLoading) {
    return (
      <div className="flex justify-center py-24">
        <Spinner size={32} />
      </div>
    );
  }

  if (!isAuthenticated) {
    const state: LoginState = {
      from: `${location.pathname}${location.search}${location.hash}`,
      notice: sessionEnd ?? undefined,
    };
    return <Navigate to="/auth/login" replace state={state} />;
  }

  return <Outlet />;
};

export default RequireAuth;
