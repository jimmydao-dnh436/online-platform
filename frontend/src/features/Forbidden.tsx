import { Link } from "react-router-dom";

// Shown in place of an admin page when the logged-in user is not an administrator (URL is kept).
const Forbidden = () => (
  <div className="mx-auto max-w-md px-4 py-24 text-center">
    <p className="text-sm font-semibold text-blue-700">403</p>
    <h1 className="mt-2 text-3xl font-bold">You don't have access to this page</h1>
    <p className="mt-3 text-gray-600">
      This area is only for administrators. If you think this is a mistake, contact an administrator.
    </p>
    <Link
      to="/"
      className="mt-6 inline-block rounded-lg bg-blue-700 px-4 py-2 text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
    >
      Back to home
    </Link>
  </div>
);

export default Forbidden;
