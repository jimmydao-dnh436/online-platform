import { NavLink } from "react-router-dom"
import { useState } from "react";
import { ChevronDown } from 'lucide-react'
import Logo from "./Logo"
import { useAuth } from "../Context";

const Dropdown = () => {
  const [isOpen, setIsOpen] = useState(false);
  return (
    <div className="flex relative">
      <button onClick={() => setIsOpen(!isOpen)} className="px-4 py-2 rounded-lg">Explore</button>
      <ChevronDown className={`translate-y-2 transition-transform duration-200 ${isOpen ? "rotate-180" : ""}`}/>
      {isOpen && (
        <div className="absolute top-full left-0 mt-2 w-36 bg-white shadow-lg rounded-lg border">
          <ul>
            <li className="px-4 py-2 hover:bg-gray-100 cursor-pointer">Profile</li>
            <li className="px-4 py-2 hover:bg-gray-100 cursor-pointer">Settings</li>
            <li className="px-4 py-2 hover:bg-gray-100 cursor-pointer">Logout</li>
          </ul>
        </div>
      )}
    </div>
  );
};

const LogIn = () => {
  return (
    <div>
      <NavLink to="/auth/signin" className="text-2xl">Sign In</NavLink>
    </div>
  );
};

const SignUp = () => {
  return (
    <div>
      <NavLink to="auth/signup" className="text-2xl">Sign Up</NavLink>
    </div>
  )
}

const Navbar = () => {
  const { user, isAuthenticated, isLoading, logout } = useAuth();

  return (
    <header>
      <nav className="bg-white flex h-20 gap-7 mx-12 my-5">
        <Logo />

        <div className="flex items-center">
          <Dropdown />
        </div>

        <div className="ml-auto flex items-center justify-end gap-6">
          {isLoading ? (
            <span>Loading...</span>
          ) : isAuthenticated ? (
            <>
              <span>{user?.displayName}</span>

              <NavLink to="/" onClick={logout}>
                Sign out
              </NavLink>
            </>
          ) : (
            <>
              <LogIn />
              <SignUp />
            </>
          )}
        </div>
      </nav>
    </header>
  );
};


export default Navbar;