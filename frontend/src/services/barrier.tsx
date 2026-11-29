import { Navigate, Outlet } from "react-router-dom";
import { useAuth } from "../Context";

const Barrier = ({
  requiredRole,
}: {
  requiredRole?: string;
}) => {
  const { user, isAuthenticated, isLoading } = useAuth();

  if (isLoading) return <div>Loading...</div>;

  if (!isAuthenticated) {
    return <Navigate to="/auth/signin" replace />;
  }

  if (requiredRole && user?.platformRole !== requiredRole) {
    return <Navigate to={user?.platformRole === "ADMIN" ? "/admin" : "/user"} replace/>
  }

  return <Outlet />;
};

export default Barrier