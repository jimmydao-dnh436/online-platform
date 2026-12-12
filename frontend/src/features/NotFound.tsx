import { Link } from "react-router-dom";

// Catch-all page for unknown URLs (route path "*").
const NotFound = () => (
  <div className="mx-auto max-w-md px-4 py-24 text-center">
    <p className="text-sm font-semibold text-blue-700">404</p>
    <h1 className="mt-2 text-3xl font-bold">Page not found</h1>
    <p className="mt-3 text-gray-600">The page you are looking for does not exist or was moved.</p>
    <Link
      to="/"
      className="mt-6 inline-block rounded-lg bg-blue-700 px-4 py-2 text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
    >
      Back to home
    </Link>
  </div>
);

export default NotFound;
