import {
  createContext,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";

import {
  login as loginRequest,
  logout as logoutRequest,
  clearTokens,
  type ProfileResponse,
} from "./services/authService";

import { apiFetch } from "./services/api";

interface AuthContextType {
  user: ProfileResponse | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  login: (identifier: string, password: string) => Promise<ProfileResponse>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | null>(null);

export const AuthProvider = ({
  children,
}: {
  children: ReactNode;
}) => {
  const [user, setUser] = useState<ProfileResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    const restoreSession = async () => {
      const accessToken = sessionStorage.getItem("accessToken");
      const refreshToken = sessionStorage.getItem("refreshToken");

      if (!accessToken && !refreshToken) {
        setIsLoading(false);
        return;
      }

      try {
        const response = await apiFetch("/auth/me");

        if (!response.ok) {
          throw new Error("Could not restore session.");
        }

        const profile: ProfileResponse = await response.json();
        setUser(profile);
      } catch (error) {
        clearTokens();
        setUser(null);
      } finally {
        setIsLoading(false);
      }
    };

    restoreSession();
  }, []);

  const login = async (
    identifier: string,
    password: string
  ) => {
    try {
      await loginRequest(identifier, password);

      const response = await apiFetch("/auth/me");

      if (!response.ok) {
        throw new Error("Could not retrieve user profile.");
      }

      const profile: ProfileResponse = await response.json();
      setUser(profile);
      return profile
    } catch (error) {
      clearTokens();
      setUser(null);
      throw error;
    }
  };

  const logout = async () => {
    try {
      await logoutRequest();
    } finally {
      setUser(null);
    }
  };

  const value: AuthContextType = {
    user,
    isAuthenticated: user !== null,
    isLoading,
    login,
    logout,
  };

  return (
    <AuthContext.Provider value={value}>
      {children}
    </AuthContext.Provider>
  );
};

// Access authentication state from child components.
export const useAuth = () => {
  const context = useContext(AuthContext);

  if (!context) {
    throw new Error("useAuth must be used inside AuthProvider");
  }

  return context;
};