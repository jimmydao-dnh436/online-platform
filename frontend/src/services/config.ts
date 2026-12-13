// Single source of truth for the backend address.
// VITE_API_BASE_URL is injected at build time (Vercel project setting or Docker build arg);
// the fallback keeps local development working with the backend on port 8080.
export const API_BASE_URL: string =
  (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/+$/, "") ??
  "http://localhost:8080/api/v1";
