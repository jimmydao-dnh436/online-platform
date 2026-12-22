import type { ReactNode } from "react";
import CopyableId from "../../components/ui/CopyableId";
import { formatDate } from "../../lib/format";
import { ACCOUNT_STATUS_LABELS, ROLE_LABELS, labelFor } from "../../lib/labels";
import { useAuth } from "../../useAuth";
import ChangePasswordForm from "./ChangePasswordForm";
import AccessibilitySettings from "./AccessibilitySettings";

// Minimal account page. The profile is the GET /auth/me result that AuthProvider already loaded, so
// no second request is needed. It sits under RequireAuth, so `user` is set when this renders.
const Account = () => {
  const { user, isOfflineSession } = useAuth();
  if (!user) return null;

  const rows: Array<[label: string, value: ReactNode]> = [
    ["Username", user.username],
    ["Display name", user.displayName],
    ["Email", user.email],
    ["Role", labelFor(ROLE_LABELS, user.platformRole)],
    ["Status", labelFor(ACCOUNT_STATUS_LABELS, user.status)],
    ["Member since", formatDate(user.createdAt)],
    // The one id a person needs: a course owner asks for it to add a teaching assistant.
    ["Account ID", <CopyableId id={user.id} label="account ID" full />],
  ];

  return (
    <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
      <h1 className="text-3xl font-bold text-gray-900">Account</h1>

      <section aria-labelledby="profile-heading" className="mt-6 rounded-xl border border-gray-200 bg-white p-5">
        <h2 id="profile-heading" className="text-lg font-semibold">Profile</h2>
        <dl className="mt-3 grid gap-x-6 gap-y-2 text-sm sm:grid-cols-[10rem_1fr]">
          {/* Offline, the device only remembers the two name fields. */}
          {(isOfflineSession ? rows.slice(0, 2) : rows).map(([label, value]) => (
            <div key={label} className="contents">
              <dt className="font-medium text-gray-700">{label}</dt>
              <dd className="break-all text-gray-900">{value}</dd>
            </div>
          ))}
        </dl>
      </section>

      <AccessibilitySettings />

      {isOfflineSession ? (
        <p className="mt-6 text-sm text-gray-700">Connect and log in again to see the rest of your account.</p>
      ) : (
        <section aria-labelledby="password-heading" className="mt-6 rounded-xl border border-gray-200 bg-white p-5">
          <h2 id="password-heading" className="text-lg font-semibold">Change password</h2>
          <ChangePasswordForm />
        </section>
      )}
    </div>
  );
};

export default Account;
