import { Outlet } from "react-router-dom";
import Forbidden from "../features/Forbidden";
import { useAuth } from "../useAuth";
import Spinner from "./ui/Spinner";

// Admin guard, mounted inside RequireAuth. It trusts only `isAdmin`, which comes from GET /auth/me;
// the backend still enforces the role on every admin endpoint, this only avoids showing a broken page.
const RequireAdmin = () => {
  const { isAdmin, isLoading } = useAuth();

  if (isLoading) {
    return (
      <div className="flex justify-center py-24">
        <Spinner size={32} />
      </div>
    );
  }

  return isAdmin ? <Outlet /> : <Forbidden />;
};

export default RequireAdmin;
