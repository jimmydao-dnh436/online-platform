interface ProgressBarProps {
  percent: number;
  /** Accessible name, e.g. the course title. */
  label: string;
}

const ProgressBar = ({ percent, label }: ProgressBarProps) => {
  // The server sends 0-100, but a bar must never overflow its track if that ever changes.
  const value = Math.min(100, Math.max(0, Math.round(percent)));
  return (
    <div
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={value}
      aria-valuetext={`${value}% complete`}
      className="h-2 w-full overflow-hidden rounded-full bg-gray-200"
    >
      <div className="progress-fill h-full bg-blue-700 transition-[width] duration-300" style={{ width: `${value}%` }} />
    </div>
  );
};

export default ProgressBar;
