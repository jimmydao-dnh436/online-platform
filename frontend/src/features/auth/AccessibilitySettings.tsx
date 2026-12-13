import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { getPreferences, resetPreferences, updatePreferences, type Preferences, type ThemeMode } from "../../services/preferencesService";
import { errorMessage } from "../../services/errors";
import { useAuth } from "../../useAuth";

const AccessibilitySettings = () => {
  const { user } = useAuth();
  const loaded = useAsync((signal) => user ? getPreferences(user.id, signal) : Promise.reject(new Error("Please log in.")), [user?.id]);
  const [draft, setDraft] = useState<Preferences | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const value = draft ?? loaded.data;
  const save = async (event: FormEvent) => {
    event.preventDefault();
    if (!user || !value) return;
    setBusy(true); setError(null); setNotice(null);
    try { const updated = await updatePreferences(user.id, value); setDraft(updated); setNotice("Display settings saved."); }
    catch (err) { setError(errorMessage(err)); }
    finally { setBusy(false); }
  };
  const reset = async () => {
    if (!user) return;
    setBusy(true); setError(null); setNotice(null);
    try { const updated = await resetPreferences(user.id); setDraft(updated); setNotice("Default display settings restored."); }
    catch (err) { setError(errorMessage(err)); }
    finally { setBusy(false); }
  };
  return <section aria-labelledby="accessibility-heading" className="surface-card mt-6 p-5 sm:p-6">
    <h2 id="accessibility-heading" className="text-xl font-bold">Display and accessibility</h2>
    <p className="mt-1 text-sm text-slate-600">Adjust the reading size and contrast for this account.</p>
    {loaded.loading && !value && <Spinner label="Loading display settings" />}
    {loaded.error !== undefined && !value && <ErrorMessage error={loaded.error} onRetry={loaded.reload} />}
    {error && <p role="alert" className="mt-4 rounded-xl bg-red-50 p-3 text-red-800">{error}</p>}
    {notice && <p role="status" className="mt-4 rounded-xl bg-teal-50 p-3 text-teal-900">{notice}</p>}
    {value && <form className="mt-5 space-y-5" onSubmit={(event) => void save(event)}>
      <label className="block font-medium">Text size: {value.fontScale}%<input type="range" min="80" max="150" step="10" value={value.fontScale} onChange={(event) => setDraft({ ...value, fontScale: Number(event.target.value) })} className="mt-2 block w-full accent-blue-700" /></label>
      <label className="block font-medium">Theme<select value={value.theme} onChange={(event) => setDraft({ ...value, theme: event.target.value as ThemeMode })} className="mt-2 block w-full rounded-xl border border-slate-300 bg-white p-3"><option value="LIGHT">Light</option><option value="DARK">Dark</option></select></label>
      <label className="flex items-center gap-3 font-medium"><input type="checkbox" checked={value.highContrast} onChange={(event) => setDraft({ ...value, highContrast: event.target.checked })} className="h-5 w-5 accent-blue-700" />Higher contrast</label>
      <div className="flex flex-wrap gap-3"><Button type="submit" loading={busy}>Save settings</Button><Button variant="secondary" loading={busy} onClick={() => void reset()}>Reset defaults</Button></div>
    </form>}
  </section>;
};

export default AccessibilitySettings;
