import { useRef, useState } from "react";
import { NavLink, useLocation } from "react-router-dom";
import { BookOpen, GraduationCap, Menu, ShieldCheck, X } from "lucide-react";

import Logo from "./Logo";
import NavProfileMenu from "./NavProfileMenu";
import NavSearch from "./NavSearch";
import NotificationBell from "../features/community/NotificationBell";
import { useAuth } from "../useAuth";

const MENU_ID = "main-menu";

// Below `lg` everything except the logo lives in a collapsible panel under the top row, so a
// 375px viewport never needs a horizontal scrollbar. From `lg` up the panel is one inline row.
const Navbar = () => {
  const { user, isAuthenticated, isAdmin, isLoading } = useAuth();
  const location = useLocation();

  // Storing the location key instead of a boolean closes the panel on every navigation
  // without an effect: a new location has a new key, so the stored value stops matching.
  const [openKey, setOpenKey] = useState<string | null>(null);
  const menuOpen = openKey === location.key;
  const toggleRef = useRef<HTMLButtonElement>(null);

  // Announcements and discussions live under /courses/... but belong to a course the person is in, not to Explore.
  const inCourse = /^\/courses\/[^/]+\/(announcements|lessons\/)/.test(location.pathname);

  const onKeyDown = (event: React.KeyboardEvent) => {
    if (menuOpen && event.key === "Escape") {
      setOpenKey(null);
      toggleRef.current?.focus();
    }
  };

  const linkStyle = ({ isActive }: { isActive: boolean }) =>
    `flex items-center gap-2 px-3 py-2 rounded-lg lg:whitespace-nowrap transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 ${
      isActive
        ? "text-blue-700 bg-blue-50"
        : "text-gray-700 hover:text-blue-700 hover:bg-gray-100"
    }`;

  return (
    <header className="w-full bg-white border-b border-gray-200">
      <nav
        aria-label="Main"
        onKeyDown={onKeyDown}
        className="flex flex-wrap items-center gap-x-4 px-4 sm:px-8 lg:min-h-20 xl:gap-x-7"
      >
        <div className="flex h-16 shrink-0 items-center lg:h-auto">
          <NavLink to="/" aria-label="LearnAnywhere home">
            <Logo />
          </NavLink>
        </div>

        <button
          ref={toggleRef}
          type="button"
          onClick={() => setOpenKey(menuOpen ? null : location.key)}
          aria-expanded={menuOpen}
          aria-controls={MENU_ID}
          aria-label="Main menu"
          className="ml-auto rounded-lg p-2 text-gray-700 hover:bg-gray-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 lg:hidden"
        >
          {menuOpen ? <X size={24} aria-hidden="true" /> : <Menu size={24} aria-hidden="true" />}
        </button>

        <div
          id={MENU_ID}
          className={`${menuOpen ? "flex" : "hidden"} w-full flex-col gap-3 pb-4 lg:flex lg:w-auto lg:min-w-0 lg:flex-1 lg:flex-row lg:flex-wrap lg:items-center lg:gap-x-2 lg:gap-y-2 lg:py-2 xl:gap-x-7`}
        >
          <NavLink to="/courses" aria-current={inCourse ? "false" : "page"} className={({ isActive }) => linkStyle({ isActive: isActive && !inCourse })}>
            Explore
          </NavLink>

          {isAuthenticated && (
            <>
              <NavLink to="/learn" className={({ isActive }) => linkStyle({ isActive: isActive || inCourse })}><GraduationCap size={18} aria-hidden="true" />My learning</NavLink>
              <NavLink to="/instructor" className={linkStyle}><BookOpen size={18} aria-hidden="true" />Instructor</NavLink>
            </>
          )}
          {isAdmin && (
            <NavLink to="/admin" className={linkStyle}><ShieldCheck size={18} aria-hidden="true" />Admin</NavLink>
          )}

          <NavSearch />

          <div className="flex flex-wrap items-center gap-4 lg:shrink-0 lg:gap-2 xl:gap-4">
            {isLoading ? (
              <span className="text-gray-600 text-sm">Loading...</span>
            ) : isAuthenticated ? (
              <>
                <NotificationBell key={user?.id} />
                <NavProfileMenu />
              </>
            ) : (
              <>
                <NavLink
                  to="/auth/login"
                  className="text-gray-700 hover:text-blue-700 font-medium whitespace-nowrap focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded"
                >
                  Log in
                </NavLink>
                <NavLink
                  to="/auth/register"
                  className="px-5 py-2.5 bg-blue-700 text-white rounded-lg hover:bg-blue-800 whitespace-nowrap focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
                >
                  Register
                </NavLink>
              </>
            )}
          </div>
        </div>
      </nav>
    </header>
  );
};

export default Navbar;
