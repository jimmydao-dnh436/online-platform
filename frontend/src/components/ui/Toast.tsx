import { useCallback, useMemo, useRef, useState, type ReactNode } from "react";
import { ToastContext, type ToastApi, type ToastKind } from "./toastContext";

interface ToastItem {
  id: number;
  message: string;
  kind: ToastKind;
}

const STYLES: Record<ToastKind, string> = {
  success: "bg-green-700 text-white",
  error: "bg-red-700 text-white",
  info: "bg-gray-900 text-white",
};

export const ToastProvider = ({ children }: { children: ReactNode }) => {
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const nextId = useRef(1);

  const dismiss = useCallback((id: number) => {
    setToasts((current) => current.filter((toast) => toast.id !== id));
  }, []);

  const show = useCallback(
    (message: string, kind: ToastKind = "info") => {
      const id = nextId.current++;
      setToasts((current) => [...current, { id, message, kind }]);
      // Auto-dismiss; errors stay longer so they can be read.
      window.setTimeout(() => dismiss(id), kind === "error" ? 8000 : 4000);
    },
    [dismiss],
  );

  const api = useMemo<ToastApi>(() => ({ show }), [show]);

  const renderToast = (toast: ToastItem) => (
    <div
      key={toast.id}
      className={`toast-motion flex items-start justify-between gap-3 rounded-lg px-4 py-3 shadow-lg ${STYLES[toast.kind]}`}
    >
      <p className="text-sm">{toast.message}</p>
      <button
        type="button"
        aria-label="Dismiss notification"
        onClick={() => dismiss(toast.id)}
        className="rounded px-1 focus:outline-none focus-visible:ring-2 focus-visible:ring-white"
      >
        x
      </button>
    </div>
  );

  return (
    <ToastContext.Provider value={api}>
      {children}
      {/* Both live regions stay mounted so screen readers announce messages added later.
          Errors go to an assertive region (role="alert") so they interrupt; success and info
          messages go to a polite one so they wait for the user to finish. */}
      <div className="fixed bottom-4 right-4 z-50 flex w-80 max-w-[calc(100vw-2rem)] flex-col gap-2">
        <div role="status" aria-live="polite" className="flex flex-col gap-2">
          {toasts.filter((toast) => toast.kind !== "error").map(renderToast)}
        </div>
        <div role="alert" className="flex flex-col gap-2">
          {toasts.filter((toast) => toast.kind === "error").map(renderToast)}
        </div>
      </div>
    </ToastContext.Provider>
  );
};
