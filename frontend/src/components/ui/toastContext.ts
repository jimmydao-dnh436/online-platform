import { createContext } from "react";

export type ToastKind = "success" | "error" | "info";

export interface ToastApi {
  /** Shows a message for a few seconds. Errors stay a little longer. */
  show: (message: string, kind?: ToastKind) => void;
}

// Separate .ts file so ToastProvider.tsx exports only a component (react-refresh rule).
export const ToastContext = createContext<ToastApi | null>(null);
