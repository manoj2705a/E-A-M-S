
import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../context/AuthContext";

export default function ProtectedRoute({ allowedRoles = [] }) {
  const { authenticated, role } = useAuth();
  const location = useLocation();

  if (!authenticated) {
    return (
      <Navigate
        to={location.pathname.startsWith("/hr") ? "/hr/login" : "/login"}
        replace
        state={{ from: location }}
      />
    );
  }

  // Normalize role values from the backend
  const normalizedRole = String(role || "")
    .replace(/^ROLE_/, "")
    .toUpperCase();

  if (
    allowedRoles.length > 0 &&
    !allowedRoles.includes(normalizedRole)
  ) {
    return (
      <Navigate
        to={normalizedRole === "HR"
          ? "/hr/dashboard"
          : "/employee/dashboard"}
        replace
      />
    );
  }

  return <Outlet />;
}
