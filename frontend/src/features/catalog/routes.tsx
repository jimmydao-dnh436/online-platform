import type { RouteObject } from "react-router-dom";
import CourseDetail from "./CourseDetail";
import CourseList from "./CourseList";
import ExploreRedirect from "./ExploreRedirect";

// Mount contract: public routes (no guard), rendered inside AppLayout. Paths are absolute.
// The Navbar search box navigates to `/courses?search=<text>`; CourseList reads `search`.
// Page components live in their own files: react-refresh requires this file to export routes only.
export const catalogRoutes: RouteObject[] = [
  { path: "/courses", element: <CourseList /> },
  { path: "/courses/:slug", element: <CourseDetail /> },
  { path: "/explore", element: <ExploreRedirect /> },
];
