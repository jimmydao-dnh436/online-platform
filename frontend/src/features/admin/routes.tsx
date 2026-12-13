import type { RouteObject } from "react-router-dom";
import AdminHome from "./AdminHome";
import AuditLog from "./AuditLog";
import CategoryMgr from "./CategoryMgr";
import CourseMgr from "./CourseMgr";
import Dashboard from "./Dashboard";
import ReportMgr from "./ReportMgr";
import UserMgr from "./UserMgr";

// Mount contract: router.tsx places these routes under RequireAuth + RequireAdmin + AppLayout,
// so every page here is already guarded and already has the Navbar/Footer. Paths are absolute.
export const adminRoutes: RouteObject[] = [
  {
    path: "/admin",
    element: <AdminHome />,
    children: [
      { index: true, element: <Dashboard /> },
      { path: "users", element: <UserMgr /> },
      { path: "courses", element: <CourseMgr /> },
      { path: "categories", element: <CategoryMgr /> },
      { path: "reports", element: <ReportMgr /> },
      { path: "audit-log", element: <AuditLog /> },
    ],
  },
];
