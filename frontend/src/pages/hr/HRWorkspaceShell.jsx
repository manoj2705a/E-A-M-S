import { NavLink, useNavigate } from "react-router-dom";
import { logout as clearAuthSession } from "../../services/authService";
import "../../styles/module.css";

export const HR_NAV_LINKS = [
  { label: "Dashboard", to: "/hr/dashboard" },
  { label: "Employees", to: "/hr/employees" },
  { label: "Attendance monitoring", to: "/hr/monitoring" },
  { label: "Attendance reports", to: "/hr/reports" },
  { label: "Access & permissions", to: "/hr/access" },
];

export default function HRWorkspaceShell({ role = "HR", children }) {
  const navigate = useNavigate();

  const handleLogout = () => {
    clearAuthSession();
    navigate("/hr/login");
  };

  return (
    <div className="eams-shell">
      <aside className="eams-sidebar">
        <div className="eams-brand">
          <span>E</span>
          <div>
            EAMS
            <small>PEOPLE PLATFORM</small>
          </div>
        </div>

        <p className="eams-nav-label">HR WORKSPACE</p>
        <nav aria-label="HR Navigation">
          {HR_NAV_LINKS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) => (isActive ? "active" : undefined)}
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        <button
          type="button"
          className="eams-logout"
          onClick={handleLogout}
        >
          Logout
        </button>
      </aside>

      <div className="eams-main">
        <header className="eams-topbar">
          <span>Human Resources Portal</span>
          <span className="eams-role-pill">{role}</span>
        </header>
        <main className="eams-content">{children}</main>
      </div>
    </div>
  );
}
