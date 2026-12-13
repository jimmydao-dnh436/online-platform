interface SpinnerProps {
  size?: number;
  /** Accessible text; use null when a parent already announces the loading state. */
  label?: string | null;
}

const Spinner = ({ size = 24, label = "Loading" }: SpinnerProps) => (
  <span role={label ? "status" : undefined} className="inline-flex items-center">
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      // motion-safe: users who asked the OS for reduced motion get a still ring, not a rotation.
      className="motion-safe:animate-spin"
      aria-hidden="true"
    >
      <circle cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" opacity="0.25" />
      <path d="M12 2a10 10 0 0 1 10 10" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
    </svg>
    {label && <span className="sr-only">{label}</span>}
  </span>
);

export default Spinner;
