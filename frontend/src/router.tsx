import { createBrowserRouter } from "react-router-dom";
import AppLayout from "./components/AppLayout";
import AppRoot from "./components/AppRoot";
import RequireAdmin from "./components/RequireAdmin";
import RequireAuth from "./components/RequireAuth";
import RouteError from "./components/RouteError";
import Home from "./features/Home";
import NotFound from "./features/NotFound";
import { accountRoutes, authRoutes } from "./features/auth/routes";
import { assessmentRoutes } from "./features/assessment/routes";
import { adminRoutes } from "./features/admin/routes";
import { catalogRoutes } from "./features/catalog/routes";
import { communityRoutes } from "./features/community/routes";
import { instructorRoutes } from "./features/instructor/routes";
import { learningRoutes } from "./features/learning/routes";

// Route tree. Feature agents edit ONLY their own features/<name>/routes.tsx; this file just mounts
// the four arrays under the right guard:
//   catalog     public
//   auth        public, full-screen (login, register, forgot/reset password)
//   account     RequireAuth
//   learning    RequireAuth
//   instructor  RequireAuth
//   admin       RequireAuth + RequireAdmin
// Login/register are full-screen (no Navbar); everything else shares AppLayout.
const router = createBrowserRouter([
  {
    element: <AppRoot />,
    errorElement: <RouteError />,
    children: [
      ...authRoutes,
      {
        element: <AppLayout />,
        children: [
          { index: true, element: <Home /> },
          ...catalogRoutes,
          {
            element: <RequireAuth />,
            children: [
              ...accountRoutes,
              ...learningRoutes,
              ...assessmentRoutes,
              ...communityRoutes,
              ...instructorRoutes,
              { element: <RequireAdmin />, children: adminRoutes },
            ],
          },
          { path: "*", element: <NotFound /> },
        ],
      },
    ],
  },
]);

export default router;
