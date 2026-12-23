import { useEffect, useRef, useState } from "react";
import { NavLink, useNavigate } from "react-router-dom";
import { ChevronDown, ClipboardList, LogOut, PlusCircle, UserCircle, UserCog, Users } from "lucide-react";

import { ROLE_LABELS, labelFor } from "../lib/labels";
import { useAuth } from "../useAuth";

// Account dropdown of the Navbar (button + popup menu with account, result, teaching and log out entries).
const NavProfileMenu = () => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const [open, setOpen] = useState(false);
  const wrapperRef = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);

  // Close on a click outside. The listener exists only while the popup is open.
  useEffect(() => {
    if (!open) return;
    const onPointerDown = (event: MouseEvent) => {
      if (!wrapperRef.current?.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", onPointerDown);
    return () => document.removeEventListener("mousedown", onPointerDown);
  }, [open]);

  // Esc is handled on the wrapper (React event) and stopped there so that the Navbar's own
  // Esc handler (collapsed mobile menu) does not also fire and steal the focus.
  const onKeyDown = (event: React.KeyboardEvent) => {
    if (open && event.key === "Escape") {
      event.stopPropagation();
      setOpen(false);
      buttonRef.current?.focus();
    }
  };

  const handleLogout = async () => {
    setOpen(false);
    // Leave the protected page only once the logout is certain (the user may cancel it), and before the user
    // is cleared: otherwise RequireAuth would redirect to the login page and win the race.
    await logout(() => navigate("/"));
  };

  return (
    <div className="relative" ref={wrapperRef} onKeyDown={onKeyDown}>
      <button
        ref={buttonRef}
        onClick={() => setOpen(!open)}
        aria-expanded={open}
        aria-haspopup="true"
        className="flex items-center gap-2 p-2 rounded-lg hover:bg-gray-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
      >
        <UserCircle size={28} className="text-gray-600" aria-hidden="true" />
        <span className="max-w-28 truncate text-sm font-medium text-gray-700 lg:sr-only xl:not-sr-only">
          {user?.displayName || "Account"}
        </span>
        <ChevronDown
          size={16}
          aria-hidden="true"
          className={`text-gray-500 transition-transform ${open ? "rotate-180" : ""}`}
        />
      </button>

      {open && (
        <div className="absolute left-0 lg:left-auto lg:right-0 top-full mt-3 w-52 max-w-[calc(100vw-2rem)] bg-white border border-gray-200 rounded-xl shadow-lg z-50 py-2">
          <div className="px-4 py-2 border-b border-gray-100">
            <p className="font-medium text-gray-800 truncate">{user?.displayName}</p>
            <p className="text-xs text-gray-600">{user && labelFor(ROLE_LABELS, user.platformRole)}</p>
          </div>

          <NavLink
            to="/account"
            className="flex items-center gap-3 px-4 py-3 text-sm text-gray-700 hover:bg-gray-100 focus:outline-none focus-visible:bg-gray-100"
            onClick={() => setOpen(false)}
          >
            <UserCog size={17} aria-hidden="true" />
            Account
          </NavLink>

          <NavLink
            to="/results"
            className="flex items-center gap-3 px-4 py-3 text-sm text-gray-700 hover:bg-gray-100 focus:outline-none focus-visible:bg-gray-100"
            onClick={() => setOpen(false)}
          >
            <ClipboardList size={17} aria-hidden="true" />
            My results
          </NavLink>

          <NavLink
            to="/instructor/assisted"
            className="flex items-center gap-3 px-4 py-3 text-sm text-gray-700 hover:bg-gray-100 focus:outline-none focus-visible:bg-gray-100"
            onClick={() => setOpen(false)}
          >
            <Users size={17} aria-hidden="true" />
            Courses you assist
          </NavLink>

          <NavLink
            to="/instructor/courses/new"
            className="flex items-center gap-3 px-4 py-3 text-sm text-gray-700 hover:bg-gray-100 focus:outline-none focus-visible:bg-gray-100"
            onClick={() => setOpen(false)}
          >
            <PlusCircle size={17} aria-hidden="true" />
            Create course
          </NavLink>

          <div className="border-t border-gray-100 mt-1 pt-1">
            <button
              onClick={() => void handleLogout()}
              className="flex items-center gap-3 w-full px-4 py-3 text-sm text-red-700 hover:bg-red-50 focus:outline-none focus-visible:bg-red-50"
            >
              <LogOut size={17} aria-hidden="true" />
              Log out
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

export default NavProfileMenu;
