import { apiJson } from "./api";
import { ApiError } from "./errors";

export type ThemeMode = "LIGHT" | "DARK";
export type Preferences = { fontScale: number; theme: ThemeMode; highContrast: boolean; revision: number; updatedAt: string | null };
export const DEFAULT_PREFERENCES: Preferences = { fontScale: 100, theme: "LIGHT", highContrast: false, revision: 0, updatedAt: null };
const storageKey = (userId: string) => `display-preferences:${userId}`;

export const cachedPreferences = (userId: string): Preferences | null => {
  try { return JSON.parse(localStorage.getItem(storageKey(userId)) ?? "null") as Preferences | null; }
  catch { return null; }
};
export const applyPreferences = (value: Preferences) => {
  document.documentElement.style.fontSize = `${value.fontScale}%`;
  document.documentElement.dataset.theme = value.theme;
  document.documentElement.dataset.highContrast = String(value.highContrast);
};
export const rememberPreferences = (userId: string, value: Preferences) => {
  localStorage.setItem(storageKey(userId), JSON.stringify(value));
  applyPreferences(value);
};
export const getPreferences = async (userId: string, signal?: AbortSignal): Promise<Preferences> => {
  try {
    const value = await apiJson<Preferences>("/me/preferences", { signal });
    rememberPreferences(userId, value);
    return value;
  } catch (error) {
    if (error instanceof ApiError && error.status === 0) {
      const value = cachedPreferences(userId);
      if (value) return value;
    }
    throw error;
  }
};
export const updatePreferences = async (userId: string, value: Preferences): Promise<Preferences> => {
  const updated = await apiJson<Preferences>("/me/preferences", { method: "PUT", json: { fontScale: value.fontScale, theme: value.theme, highContrast: value.highContrast, expectedRevision: value.revision } });
  rememberPreferences(userId, updated);
  return updated;
};
export const resetPreferences = async (userId: string): Promise<Preferences> => {
  const updated = await apiJson<Preferences>("/me/preferences/reset", { method: "POST" });
  rememberPreferences(userId, updated);
  return updated;
};
