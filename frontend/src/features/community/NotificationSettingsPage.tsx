import { useState } from "react";
import { Link } from "react-router-dom";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import { useOnline } from "../../hooks/useOnline";
import {
  getNotificationPreferences,
  updateNotificationPreferences,
  type NotificationPreferences,
  type PreferenceName,
} from "../../services/communityService";
import { errorMessage } from "../../services/errors";
import { useAuth } from "../../useAuth";
import NeedsConnection from "./NeedsConnection";

const OPTIONS: { name: PreferenceName; label: string; help: string }[] = [
  { name: "courseAnnouncements", label: "Course announcements", help: "When an instructor posts an announcement." },
  { name: "deadlineReminders", label: "Deadline reminders", help: "In the day before a deadline set by an instructor." },
  { name: "emailEnabled", label: "Email copies", help: "Your choice is saved, but this site does not send emails yet." },
];

const Settings = () => {
  const toast = useToast();
  const loaded = useAsync((signal) => getNotificationPreferences(signal), []);
  const [saved, setSaved] = useState<NotificationPreferences | null>(null);
  const [busy, setBusy] = useState(false);
  const preferences = saved ?? loaded.data;

  const change = async (name: PreferenceName, value: boolean) => {
    setBusy(true);
    try {
      setSaved(await updateNotificationPreferences({ [name]: value }));
      toast.show("Setting saved.", "success");
    } catch (err) {
      toast.show(errorMessage(err), "error");
    } finally {
      setBusy(false);
    }
  };

  if (loaded.error !== undefined) return <ErrorMessage error={loaded.error} onRetry={loaded.reload} />;
  if (!preferences) return <Spinner label="Loading your settings" />;
  return (
    <fieldset disabled={busy} className="space-y-3">
      <legend className="sr-only">Notifications you receive</legend>
      {OPTIONS.map((option) => (
        <label key={option.name} className="flex items-start gap-3 rounded-xl border border-gray-200 bg-white p-4">
          <input
            type="checkbox"
            className="mt-1 h-5 w-5"
            checked={preferences[option.name]}
            aria-label={option.label}
            aria-describedby={`${option.name}-help`}
            onChange={(event) => void change(option.name, event.target.checked)}
          />
          <span>
            <span className="block font-medium text-gray-900">{option.label}</span>
            <span id={`${option.name}-help`} className="block text-sm text-gray-600">{option.help}</span>
          </span>
        </label>
      ))}
      <p className="text-sm text-gray-600">Replies to your comments and moderation messages are always shown here.</p>
    </fieldset>
  );
};

const NotificationSettingsPage = () => {
  const { user, isOfflineSession } = useAuth();
  const online = useOnline();
  return (
    <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
      <Link to="/notifications" className="text-sm text-blue-700 underline">Back to notifications</Link>
      <h1 className="mt-2 text-3xl font-bold text-gray-900">Notification settings</h1>
      <div className="mt-6">
        {!online || isOfflineSession ? <NeedsConnection what="Notification settings" /> : <Settings key={user?.id} />}
      </div>
    </div>
  );
};

export default NotificationSettingsPage;
