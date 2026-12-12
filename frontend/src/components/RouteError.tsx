import { isRouteErrorResponse, Link, useRouteError } from "react-router-dom";

// errorElement for the root route: catches render/loader errors thrown by any page.
const RouteError = () => {
  const error = useRouteError();
  const notFound = isRouteErrorResponse(error) && error.status === 404;

  return (
    <main className="mx-auto max-w-md px-4 py-24 text-center">
      <h1 className="text-3xl font-bold">{notFound ? "Page not found" : "Something went wrong"}</h1>
      <p className="mt-3 text-gray-600">
        {notFound
          ? "The page you are looking for does not exist."
          : "An unexpected error occurred. Try again, or go back to the home page."}
      </p>
      <Link
        to="/"
        className="mt-6 inline-block rounded-lg bg-blue-700 px-4 py-2 text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
      >
        Back to home
      </Link>
    </main>
  );
};

export default RouteError;
