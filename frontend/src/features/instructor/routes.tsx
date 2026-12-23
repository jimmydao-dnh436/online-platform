import type { RouteObject } from "react-router-dom";
import AssistedCourse from "./AssistedCourse";
import AssistedCourses from "./AssistedCourses";
import CourseEditor from "./CourseEditor";
import MyCourses from "./MyCourses";
import NewCourse from "./NewCourse";

// Mount contract: router.tsx places these routes under RequireAuth + AppLayout (login required).
// Per-course permissions (owner/team) are enforced by the backend; pages show a friendly 403.
// Paths are absolute. React Router ranks the static "new" segment above ":id", so "new" is never an id.
export const instructorRoutes: RouteObject[] = [
  { path: "/instructor", element: <MyCourses /> },
  { path: "/instructor/assisted", element: <AssistedCourses /> },
  { path: "/instructor/assisted/:courseId", element: <AssistedCourse /> },
  { path: "/instructor/courses/new", element: <NewCourse /> },
  { path: "/instructor/courses/:id", element: <CourseEditor /> },
];
