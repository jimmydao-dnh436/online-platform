import { useMemo, useState, useSyncExternalStore } from "react";
import { clearSyncNotices, onOfflineChange, rawSyncNotices } from "../services/offlineLearning";

const onConnectivity = (listener: () => void) => {
  window.addEventListener("online", listener);
  window.addEventListener("offline", listener);
  return () => {
    window.removeEventListener("online", listener);
    window.removeEventListener("offline", listener);
  };
};

interface AccountNoticesProps {
  userId: string | undefined;
  isOfflineSession: boolean;
}

// Messages about offline work that can appear on any page. Rendered by AuthProvider, which sits
// outside the router, hence a plain link (a full page load) to the login page.
const AccountNotices = ({ userId, isOfflineSession }: AccountNoticesProps) => {
  const online = useSyncExternalStore(onConnectivity, () => navigator.onLine);
  const raw = useSyncExternalStore(onOfflineChange, () => rawSyncNotices(userId));
  const notices = useMemo(() => JSON.parse(raw) as string[], [raw]);
  const [loginDismissed, setLoginDismissed] = useState(false);
  const askLogin = isOfflineSession && online && !loginDismissed;

  if (!askLogin && notices.length === 0) return null;

  return (
    <div className="fixed inset-x-0 bottom-0 z-40 mx-auto flex max-h-[50vh] w-full max-w-2xl flex-col gap-2 overflow-y-auto p-3">
      {askLogin && (
        <div role="status" className="rounded-xl border border-blue-300 bg-blue-50 p-4 text-sm text-blue-950 shadow-lg">
          <p>You are back online. Log in again to send the work saved on this device.</p>
          <div className="mt-2 flex gap-4">
            <a href="/auth/login" className="font-semibold underline">Log in</a>
            <button type="button" className="underline" onClick={() => setLoginDismissed(true)}>Not now</button>
          </div>
        </div>
      )}
      {userId && notices.length > 0 && (
        <div role="alert" className="rounded-xl border border-amber-300 bg-amber-50 p-4 text-sm text-amber-950 shadow-lg">
          <p className="font-semibold">Some offline work could not be saved</p>
          <ul className="mt-1 list-disc pl-5">
            {notices.map((notice) => <li key={notice}>{notice}</li>)}
          </ul>
          <button type="button" className="mt-2 font-semibold underline" onClick={() => clearSyncNotices(userId)}>Dismiss</button>
        </div>
      )}
    </div>
  );
};

export default AccountNotices;
