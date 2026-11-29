const AUTH_URL = "http://localhost:8080/api/v1/auth";

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
}

export interface ProfileResponse {
  id: string;
  username: string;
  email: string;
  displayName: string;
  platformRole: string;
  status: string;
  createdAt: string;
}

export const login = async (
  identifier: string,
  password: string
): Promise<AuthResponse> => {
  const response = await fetch(`${AUTH_URL}/login`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ identifier, password }),
  });

  const data = await response.json();

  if (!response.ok) {
    throw new Error(data.detail || "Invalid username or password.");
  }

  sessionStorage.setItem("accessToken", data.accessToken);
  sessionStorage.setItem("refreshToken", data.refreshToken);

  return data as AuthResponse;
};

export const getProfile = async (accessToken: string): Promise<ProfileResponse> => {
  const response = await fetch(`${AUTH_URL}/me`, {
    headers: {Authorization: `Bearer ${accessToken}`,},
  });

  const data = await response.json();

  if (!response.ok) {
    throw new Error(data.detail || "Could not retrieve user profile.");
  }

  return data as ProfileResponse;
};

export const clearTokens = () => {
  sessionStorage.removeItem("accessToken");
  sessionStorage.removeItem("refreshToken");
};

export const refreshToken = async (): Promise<AuthResponse> => {
  const currentRefreshToken = sessionStorage.getItem("refreshToken");

  if (!currentRefreshToken) {
    throw new Error("No refresh token available.");
  }

  const response = await fetch(`${AUTH_URL}/refresh`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      refreshToken: currentRefreshToken,
    }),
  });

  const data = await response.json();

  if (!response.ok) {
    clearTokens();
    throw new Error("Session expired. Please sign in again.");
  }

  sessionStorage.setItem("accessToken", data.accessToken);
  sessionStorage.setItem("refreshToken", data.refreshToken);

  return data as AuthResponse;
};

export const logout = async (): Promise<void> => {
  const currentRefreshToken = sessionStorage.getItem("refreshToken");

  try {
    if (currentRefreshToken) {
      await fetch(`${AUTH_URL}/logout`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          refreshToken: currentRefreshToken,
        }),
      });
    }
  } finally {
    clearTokens();
  }
};