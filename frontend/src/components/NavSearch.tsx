import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { Search } from "lucide-react";

// Navbar search box. It navigates to the catalog page, which owns the actual query.
const NavSearch = () => {
  const navigate = useNavigate();
  const [query, setQuery] = useState("");

  const handleSubmit = (e: React.SyntheticEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!query.trim()) return;
    // `search` is the query parameter name the catalog page reads.
    navigate(`/courses?search=${encodeURIComponent(query.trim())}`);
  };

  return (
    // From `lg` the row may wrap (very large text, many links) instead of squeezing the box to
    // nothing or overflowing the page; `lg:min-w-40` is what triggers that wrap.
    <form onSubmit={handleSubmit} role="search" className="w-full min-w-0 lg:min-w-28 lg:flex-1 xl:min-w-40">
      <div className="flex items-center bg-gray-100 rounded-lg px-3 py-2 border border-transparent focus-within:border-blue-500 focus-within:bg-white transition-colors">
        <Search size={19} className="text-gray-600 shrink-0" aria-hidden="true" />
        {/* placeholder-gray-600 on gray-100 is roughly 6.9:1, above the 4.5:1 AA minimum. */}
        <input
          type="search"
          aria-label="Search courses"
          placeholder="Search courses..."
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          className="w-full min-w-0 bg-transparent outline-none px-2 text-sm text-gray-800 placeholder:text-gray-600"
        />
      </div>
    </form>
  );
};

export default NavSearch;
