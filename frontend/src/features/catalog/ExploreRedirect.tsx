import { Navigate, useLocation } from "react-router-dom";

// Old /explore links keep working and keep their query string (for example ?search=...).
const ExploreRedirect = () => {
  const { search } = useLocation();
  return <Navigate to={{ pathname: "/courses", search }} replace />;
};

export default ExploreRedirect;
