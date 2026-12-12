import { Link } from "react-router-dom";
import { useAuth } from "../useAuth";

// Landing page. Navbar, Footer and <main> come from AppLayout.
const linkBase =
  "rounded-lg px-5 py-3 font-medium focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2";

function Home() {
  const { isAuthenticated, isLoading } = useAuth();

  return (
    <section className="mx-auto max-w-3xl px-6 py-20 text-center">
      <h1 className="text-4xl font-bold text-gray-900">Learn anywhere, at your own pace</h1>
      <p className="mt-4 text-lg text-gray-700">
        Browse courses, follow your progress, and study with tools built to be accessible to everyone.
      </p>

      <div className="mt-8 flex flex-wrap items-center justify-center gap-4">
        <Link to="/courses" className={`${linkBase} bg-blue-700 text-white hover:bg-blue-800`}>
          Explore courses
        </Link>

        {/* Hide the account actions until the stored session is known, to avoid a flash of wrong buttons. */}
        {!isLoading && isAuthenticated && (
          <Link to="/learn" className={`${linkBase} border border-gray-300 bg-white text-gray-800 hover:bg-gray-100`}>
            My learning
          </Link>
        )}
        {!isLoading && !isAuthenticated && (
          <>
            <Link to="/auth/login" className={`${linkBase} border border-gray-300 bg-white text-gray-800 hover:bg-gray-100`}>
              Log In
            </Link>
            <Link to="/auth/register" className={`${linkBase} border border-gray-300 bg-white text-gray-800 hover:bg-gray-100`}>
              Register
            </Link>
          </>
        )}
      </div>
    </section>
  );
}

export default Home;
