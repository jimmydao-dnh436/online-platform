import { useEffect, useRef } from "react";
import { Outlet, useLocation } from "react-router-dom";
import { usePageTitle } from "../hooks/usePageTitle";
import { MAIN_ID } from "../mainId";
import { titleForPath } from "../routeTitles";

// Root route element. It does the per-navigation accessibility work that no single page owns:
// the document title follows the route, and keyboard/screen-reader focus moves to <main> after a
// route change (a single-page app otherwise leaves focus on a link that no longer exists).
//
// It no longer redirects on session expiry: RequireAuth does that for protected routes only, so a
// visitor whose session ended keeps browsing public pages as a guest.
const AppRoot = () => {
  const { pathname } = useLocation();
  usePageTitle(titleForPath(pathname));

  // Compare with the previous path (not "is this the first run") so React StrictMode's double
  // effect run in development does not steal focus on the initial load.
  const previousPath = useRef(pathname);
  useEffect(() => {
    if (previousPath.current === pathname) return;
    previousPath.current = pathname;
    document.getElementById(MAIN_ID)?.focus();
  }, [pathname]);

  return <Outlet />;
};

export default AppRoot;
