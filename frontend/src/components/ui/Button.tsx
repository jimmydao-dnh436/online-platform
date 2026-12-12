import type { ButtonHTMLAttributes } from "react";
import Spinner from "./Spinner";

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: "primary" | "secondary" | "danger" | "ghost";
  size?: "sm" | "md";
  /** Shows a spinner and blocks clicks while an async action runs. */
  loading?: boolean;
}

// Explicit colours (not theme tokens) so contrast stays at WCAG AA: white on blue-700 / red-700.
const VARIANTS = {
  primary: "bg-blue-700 text-white hover:bg-blue-800",
  secondary: "bg-white text-gray-800 border border-gray-300 hover:bg-gray-100",
  danger: "bg-red-700 text-white hover:bg-red-800",
  ghost: "bg-transparent text-gray-700 hover:bg-gray-100",
};

const SIZES = {
  sm: "px-3 py-1.5 text-sm",
  md: "px-4 py-2 text-base",
};

const Button = ({
  variant = "primary",
  size = "md",
  loading = false,
  disabled,
  className = "",
  type = "button",
  children,
  ...props
}: ButtonProps) => (
  <button
    type={type}
    disabled={disabled || loading}
    aria-busy={loading || undefined}
    className={`inline-flex items-center justify-center gap-2 rounded-lg font-medium transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2 disabled:opacity-60 disabled:cursor-not-allowed ${VARIANTS[variant]} ${SIZES[size]} ${className}`}
    {...props}
  >
    {loading && <Spinner size={16} />}
    {children}
  </button>
);

export default Button;
