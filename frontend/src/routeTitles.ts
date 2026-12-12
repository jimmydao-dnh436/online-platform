import { matchPath } from "react-router-dom";

// Page title per route pattern, kept in one table so the titles can be reviewed together and the
// feature route files stay untouched. First match wins, so specific patterns come before ":param".
const ROUTE_TITLES: ReadonlyArray<readonly [pattern: string, title: string]> = [
  ["/", "Home"],
  ["/courses", "Courses"],
  ["/courses/:slug", "Course"],
  ["/explore", "Courses"],
  ["/learn", "My learning"],
  ["/learn/:courseId", "Learning"],
  ["/instructor", "Instructor"],
  ["/instructor/courses/new", "New course"],
  ["/instructor/courses/:id", "Edit course"],
  ["/admin", "Admin dashboard"],
  ["/admin/users", "Admin: users"],
  ["/admin/courses", "Admin: courses"],
  ["/admin/categories", "Admin: categories"],
  ["/admin/reports", "Admin: reports"],
  ["/admin/audit-log", "Admin: audit log"],
  ["/auth/login", "Log in"],
  ["/auth/register", "Create account"],
  ["/auth/forgot-password", "Forgot password"],
  ["/auth/reset-password", "Reset password"],
  ["/account", "Account"],
];

/** Title for a pathname, or undefined when no route table entry matches (404 and sub-pages). */
export const titleForPath = (pathname: string): string | undefined => {
  for (const [pattern, title] of ROUTE_TITLES) {
    if (matchPath({ path: pattern, end: true }, pathname)) return title;
  }
  return pathname.startsWith("/admin/") ? "Admin" : "Page not found";
};
