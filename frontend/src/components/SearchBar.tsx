import { useState, type ChangeEvent, type FormEvent } from "react";
import searchIcon from "../assets/search.svg";

interface SearchBarProps {
  value?: string;
  onChange?: (value: string) => void;
  onSubmit?: (value: string) => void;
  placeholder?: string;
  className?: string;
}

const SearchBar = ({
  value,
  onChange,
  onSubmit,
  placeholder = "Search by course title",
  className = "",
}: SearchBarProps) => {
  const [internalValue, setInternalValue] = useState("");
  const isControlled = value !== undefined;
  const currentValue = isControlled ? value : internalValue;

  const handleChange = (e: ChangeEvent<HTMLInputElement>) => {
    const nextValue = e.target.value;
    if (!isControlled) {
      setInternalValue(nextValue);
    }
    onChange?.(nextValue);
  };

  const handleSubmit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    onSubmit?.(currentValue);
  };

  return (
    <form
      role="search"
      onSubmit={handleSubmit}
      className={`bg-white border border-[#e2e8f0] border-solid h-11 w-full rounded-lg px-3 transition-colors focus-within:border-blue-400 ${className}`}
    >
      <label className="flex size-full cursor-text items-center gap-2">
        <img
          src={searchIcon}
          alt=""
          width={18}
          height={18}
          aria-hidden="true"
          className="block shrink-0"
        />
        <input
          type="text"
          value={currentValue}
          onChange={handleChange}
          placeholder={placeholder}
          aria-label={placeholder}
          className="w-full min-w-0 bg-transparent outline-none font-display font-normal text-[13px] leading-4 text-slate-900 placeholder:text-[#64748b]"
        />
      </label>
    </form>
  );
};

export default SearchBar;
