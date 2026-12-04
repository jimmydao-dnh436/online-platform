import { useState } from "react";
import { NavLink, useNavigate } from "react-router-dom";
import {
  ChevronDown,
  Bell,
  UserCircle,
  BookOpen,
  PlusCircle,
  User,
  LogOut,
  Search,
} from "lucide-react";

import Logo from "./Logo";
import { useAuth } from "../Context";

const Navbar = () => {
  const {
    user,
    isAuthenticated,
    isLoading,
    logout,
  } = useAuth();

  const navigate = useNavigate();

  const [profileOpen, setProfileOpen] = useState(false);
  const [notificationOpen, setNotificationOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState("");

  const linkStyle = ({ isActive }: { isActive: boolean }) =>
    `flex items-center gap-2 px-3 py-2 rounded-lg whitespace-nowrap transition-colors ${
      isActive
        ? "text-blue-600 bg-blue-50"
        : "text-gray-600 hover:text-blue-600 hover:bg-gray-100"
    }`;

  const handleSearch = (e: React.SyntheticEvent<HTMLFormElement>) => {
    e.preventDefault();

    if (!searchQuery.trim()) return;

    navigate(`/explore?search=${encodeURIComponent(searchQuery.trim())}`);
  };

  return (
    <header className="w-full bg-white border-b border-gray-200">
      <nav className="bg-white flex items-center justify-start h-20 w-full px-8 gap-7">

        <div className="shrink-0">
          <Logo />
        </div>

        <div className="flex flex-1 min-w-0 items-center gap-7">

          <NavLink to="/explore" className={linkStyle}>
            Explore
            <ChevronDown size={16} />
          </NavLink>

          <form
            onSubmit={handleSearch}
            className="flex-1 min-w-0"
          >
            <div className="flex items-center bg-gray-100 rounded-lg px-3 py-2 border border-transparent focus-within:border-blue-400 focus-within:bg-white transition-colors">

              <Search size={19} className="text-gray-400 shrink-0" />

              <input
                type="text"
                placeholder="Search courses..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="w-full bg-transparent outline-none px-2 text-sm text-gray-700 placeholder:text-gray-400"
              />
            </div>

          </form>          
          {isAuthenticated && (
            <>
              <NavLink to="/courses" className={linkStyle}><BookOpen size={18} />My Courses</NavLink>
              <NavLink to="/courses/create" className={linkStyle}><PlusCircle size={18} />Create Course</NavLink>  
            </>
          )}
        </div>

        <div className="flex items-center gap-4 shrink-0">

          {isLoading ? (
            <span className="text-gray-400 text-sm">Loading...</span>
          ) : isAuthenticated ? (
            <>
              <div className="relative">
                <button
                  onClick={() => {
                    setNotificationOpen(!notificationOpen);
                    setProfileOpen(false);
                  }}
                  aria-label="Notifications"
                  aria-expanded={notificationOpen}
                  className="relative p-2 rounded-full hover:bg-gray-100"
                >
                  <Bell size={22} className="text-gray-600" />
                  <span className="absolute top-1.5 right-1.5 w-2 h-2 bg-red-500 rounded-full" />
                </button>

                {notificationOpen && (
                  <div className="absolute right-0 top-full mt-3 w-72 bg-white border border-gray-200 rounded-xl shadow-lg z-50 p-4">
                    <h3 className="font-semibold text-gray-800">
                      Notifications
                    </h3>
                    <p className="text-sm text-gray-500 mt-3">
                      You're all caught up!
                    </p>
                  </div>
                )}
              </div>

              <div className="relative">
                <button
                  onClick={() => {
                    setProfileOpen(!profileOpen);
                    setNotificationOpen(false);
                  }}
                  aria-expanded={profileOpen}
                  aria-haspopup="true"
                  className="flex items-center gap-2 p-2 rounded-lg hover:bg-gray-100"
                >
                  <UserCircle size={28} className="text-gray-600" />

                  <span className="text-sm font-medium text-gray-700 max-w-28 truncate">
                    {user?.displayName || "Account"}
                  </span>

                  <ChevronDown
                    size={16}
                    className={`text-gray-500 transition-transform ${
                      profileOpen ? "rotate-180" : ""
                    }`}
                  />
                </button>

                {profileOpen && (
                  <div className="absolute right-0 top-full mt-3 w-52 bg-white border border-gray-200 rounded-xl shadow-lg z-50 py-2">

                    <div className="px-4 py-2 border-b border-gray-100">
                      <p className="font-medium text-gray-800">
                        {user?.displayName}
                      </p>
                      <p className="text-xs text-gray-500">
                        {user?.platformRole}
                      </p>
                    </div>

                    <NavLink
                      to="/profile"
                      className="flex items-center gap-3 px-4 py-3 text-sm text-gray-600 hover:bg-gray-100"
                      onClick={() => setProfileOpen(false)}
                    >
                      <User size={17} />
                      Profile
                    </NavLink>


                    <div className="border-t border-gray-100 mt-1 pt-1">
                      <button
                        onClick={() => {
                          setProfileOpen(false);
                          logout();
                        }}
                        className="flex items-center gap-3 w-full px-4 py-3 text-sm text-red-600 hover:bg-red-50"
                      >
                        <LogOut size={17} />
                        Log out
                      </button>
                    </div>

                  </div>
                )}
              </div>
            </>
          ) : (
            <>
              <NavLink
                to="/auth/login"
                className="text-gray-600 hover:text-blue-600 font-medium whitespace-nowrap"
              >
                Log In
              </NavLink>

              <NavLink
                to="/auth/register"
                className="px-5 py-2.5 bg-blue-600 text-white rounded-lg hover:bg-blue-700 whitespace-nowrap"
              >
                Register
              </NavLink>
            </>
          )}

        </div>
      </nav>
    </header>
  );
};

export default Navbar;