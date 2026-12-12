import { useEffect } from "react";
import { useAuth } from "../useAuth";
import { applyPreferences, cachedPreferences, DEFAULT_PREFERENCES, getPreferences } from "../services/preferencesService";

const PreferencesLoader = () => {
  const { user } = useAuth();
  const userId = user?.id;
  useEffect(() => {
    if (!userId) { applyPreferences(DEFAULT_PREFERENCES); return; }
    applyPreferences(cachedPreferences(userId) ?? DEFAULT_PREFERENCES);
    const controller = new AbortController();
    void getPreferences(userId, controller.signal).catch(() => undefined);
    return () => controller.abort();
  }, [userId]);
  return null;
};

export default PreferencesLoader;
