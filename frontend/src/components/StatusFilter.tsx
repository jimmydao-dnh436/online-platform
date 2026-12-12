import { ChevronDown } from "lucide-react";

export interface StatusOption {
  label: string;
  value: string;
}

interface StatusFilterProps {
  value: string;
  onChange: (value: string) => void;
  options: StatusOption[];
  placeholder?: string;
  ariaLabel?: string;
  className?: string;
}

const StatusFilter = ({
  value,
  onChange,
  options,
  placeholder = "All statuses",
  ariaLabel = "Filter by status",
  className = "",
}: StatusFilterProps) => {
  return (
    <div className={`relative h-11 w-50 shrink-0 ${className}`}>
      <select
        value={value}
        onChange={(e) => onChange(e.target.value)}
        aria-label={ariaLabel}
        className={`h-full w-full appearance-none rounded-lg border border-[#e2e8f0] bg-white pl-3 pr-9 text-[13px] leading-4 outline-none transition-colors focus:border-blue-400 cursor-pointer ${
          value ? "text-[#17223b]" : "text-[#64748b]"
        }`}
      >
        <option value="">{placeholder}</option>
        {options.map((opt) => (
          <option key={opt.value} value={opt.value}>
            {opt.label}
          </option>
        ))}
      </select>

      <ChevronDown
        size={16}
        className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-[#64748b]"
      />
    </div>
  );
};

export default StatusFilter;