import { refreshToken, clearTokens } from "./authService";

const API_BASE_URL = "http://localhost:8080/api/v1";

let refreshPromise: Promise<void> | null = null;

const getNewAccessToken = async (): Promise<void> => {
  if (!refreshPromise) {
    refreshPromise = refreshToken()
      .then(() => {})
      .finally(() => {
        refreshPromise = null;
      });
  }

  return refreshPromise;
};

export const apiFetch = async (
  endpoint: string,
  options: RequestInit = {}
): Promise<Response> => {
  const sendRequest = (accessToken: string | null) => {
    const headers = new Headers(options.headers);

    if (accessToken) {
      headers.set("Authorization", `Bearer ${accessToken}`);
    }

    return fetch(`${API_BASE_URL}${endpoint}`, {
      ...options,
      headers,
    });
  };

  let accessToken = sessionStorage.getItem("accessToken");
  let response = await sendRequest(accessToken);

  if (response.status !== 401) {
    return response;
  }

  try {
    await getNewAccessToken();

    accessToken = sessionStorage.getItem("accessToken");
    response = await sendRequest(accessToken);

    return response;
  } catch (error) {
    clearTokens();
    throw error;
  }
};