import { NavLink, useNavigate } from "react-router-dom";
import { logout } from "../services/authService";

export default function ModuleShell({ role = "Employee", children }) {
  const navigate = useNavigate();
  const hrLinks = [
    ["/hr/dashboard", "Dashboard"], ["/hr/employees", "Employees"],
    ["/hr/monitoring", "Attendance monitoring"], ["/hr/reports", "Attendance reports"],
    ["/hr/access", "Access & permissions"],
  ];
  const employeeLinks = [
    ["/employee/dashboard", "Dashboard"], ["/employee/attendance", "My attendance"],
  ];
  const links = role === "HR" ? hrLinks : employeeLinks;

  function handleLogout() {
    logout();
    navigate(role === "HR" ? "/hr/login" : "/login");
  }

  return (
    <div className="eams-shell">
      <aside className="eams-sidebar">
        <div className="eams-brand"><span>E</span><div>EAMS<small>PEOPLE PLATFORM</small></div></div>
        <div className="eams-nav-label">WORKSPACE</div>
        <nav>{links.map(([to, label]) => <NavLink key={to} to={to} end>{label}</NavLink>)}</nav>
        <button className="eams-logout" onClick={handleLogout}>↪ &nbsp; Log out</button>
      </aside>
      <main className="eams-main">
        <header className="eams-topbar"><span>{role} workspace</span><span className="eams-role-pill">{role}</span></header>
        <div className="eams-content">{children}</div>
      </main>
    </div>
  );
}
