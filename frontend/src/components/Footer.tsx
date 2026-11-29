import { Link } from "react-router-dom";

const Footer = () => {
  return (
    <footer className="w-full h-22 bg-white border-t border-gray-200">
      <div className="h-full mx-20 flex items-center justify-between">

        {/* Left: Description */}
        <p className="text-sm text-muted-foreground">
          © 2026 LearnAnyWhere. Learn something new everyday.
        </p>

        {/* Right: Links */}
        <nav className="flex items-center gap-6">
          <Link to="/help" className="text-sm hover:text-primary">
            Help Center
          </Link>

          <Link to="/terms" className="text-sm hover:text-primary">
            Terms
          </Link>

          <Link to="/privacy" className="text-sm hover:text-primary">
            Privacy
          </Link>
        </nav>

      </div>
    </footer>
  );
};

export default Footer;