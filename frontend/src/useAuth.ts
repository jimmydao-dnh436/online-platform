import { useContext } from "react";
import { AuthContext } from "./authContext";

// Access authentication state from child components.
export const useAuth = () => {
  const context = useContext(AuthContext);

  if (!context) {
    throw new Error("useAuth must be used inside AuthProvider");
  }

  return context;
};
