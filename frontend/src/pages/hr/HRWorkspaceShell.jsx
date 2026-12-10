
import { NavLink, useNavigate } from "react-router-dom";
import {
  FileBarChart2,
  LayoutDashboard,
  LogOut,
  Users,
  ClipboardCheck,
  ShieldCheck,
} from "lucide-react";
import { logout } from "../../services/authService";
import "../../styles/module.css";

export const HR_NAV_LINKS = [
  { label: "Dashboard", to: "/hr/dashboard", icon: LayoutDashboard },
  { label: "Employee Management", to: "/hr/employees", icon: Users },
  { label: "Attendance Monitoring", to: "/hr/monitoring", icon: ClipboardCheck },
  { label: "Attendance Reports", to: "/hr/reports", icon: FileBarChart2 },
  { label: "Access Management", to: "/hr/access", icon: ShieldCheck },
];

export default function HRWorkspaceShell({ role = "HR", children }) {
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout().catch(() => {});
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
          {HR_NAV_LINKS.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  isActive ? "active" : undefined
                }
              >
                <Icon size={16} />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <button
          type="button"
          className="eams-logout"
          onClick={handleLogout}
        >
          <LogOut size={16} />
          <span>Logout</span>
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
