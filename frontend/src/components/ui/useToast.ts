import { useContext } from "react";
import { ToastContext } from "./toastContext";

/** Returns `{ show }`; must be called under ToastProvider (mounted in main.tsx). */
export const useToast = () => {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error("useToast must be used inside ToastProvider");
  }
  return context;
};
