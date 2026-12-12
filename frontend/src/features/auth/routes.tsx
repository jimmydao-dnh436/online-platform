import type { RouteObject } from "react-router-dom";
import Account from "./Account";
import ForgotPassword from "./ForgotPassword";
import LogIn from "./LogIn";
import Register from "./Register";
import ResetPassword from "./ResetPassword";

// Mount contract: router.tsx places these full-screen pages (no Navbar/Footer) directly under the
// root route. They are public.
export const authRoutes: RouteObject[] = [
  { path: "/auth/login", element: <LogIn /> },
  { path: "/auth/register", element: <Register /> },
  { path: "/auth/forgot-password", element: <ForgotPassword /> },
  { path: "/auth/reset-password", element: <ResetPassword /> },
];

// Mount contract: router.tsx places these under RequireAuth + AppLayout (login required).
export const accountRoutes: RouteObject[] = [{ path: "/account", element: <Account /> }];
