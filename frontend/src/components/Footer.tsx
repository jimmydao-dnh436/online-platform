import { Link } from "react-router-dom";

// Only links to pages that exist. Help/Terms/Privacy pages do not exist yet, so they are not shown.
// Fluid padding and wrapping keep the footer inside a 375px viewport (fixed margins used to overflow).
const Footer = () => {
  return (
    <footer className="w-full bg-white border-t border-gray-200">
      <div className="mx-auto flex flex-wrap items-center justify-between gap-x-6 gap-y-3 px-4 py-6 sm:px-8 lg:px-20">

        {/* Left: Description */}
        <p className="text-sm text-gray-600">
          © 2026 LearnAnywhere. Learn something new every day.
        </p>

        {/* Right: Links */}
        <nav aria-label="Footer" className="flex items-center gap-6">
          <Link to="/courses" className="text-sm text-gray-700 hover:text-blue-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded">
            Browse courses
          </Link>
        </nav>

      </div>
    </footer>
  );
};

export default Footer;
