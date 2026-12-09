import { useCallback, useEffect, useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
  Users,
  UserCheck,
  UserPlus,
  CalendarDays,
  UserX,
  ArrowUpRight,
  ClipboardList,
  FileBarChart,
  ShieldCheck,
  Clock3,
  MoreHorizontal,
  RefreshCw,
  AlertCircle,
} from "lucide-react";
import api from "../../services/api";
import HRWorkspaceShell from "./HRWorkspaceShell";

function PageTitle({ eyebrow, title, subtitle, action }) {
  return (
    <div className="eams-page-title">
      <div>
        {eyebrow && <p className="eams-eyebrow">{eyebrow}</p>}
        <h1>{title}</h1>
        {subtitle && <p>{subtitle}</p>}
      </div>
      {action}
    </div>
  );
}

function getInitials(name, employeeId) {
  const cleaned = String(name || "").trim();
  if (!cleaned) return String(employeeId || "E").slice(0, 2).toUpperCase();
  return cleaned
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || "")
    .join("");
}

function formatTime(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("en-IN", {
    hour: "2-digit",
    minute: "2-digit",
    hour12: true,
  }).format(date);
}

function todayLabel() {
  return new Intl.DateTimeFormat("en-IN", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(new Date());
}

const quickActions = [
  {
    title: "Register new employee",
    description: "Create employee profile & assign login email and password",
    to: "/hr/register",
    icon: UserPlus,
  },
  {
    title: "Attendance reports",
    description: "Review daily, monthly & punctuality reports",
    to: "/hr/reports",
    icon: FileBarChart,
  },
  {
    title: "Employee profile view",
    description: "Browse employees & inspect individual profile and attendance metrics",
    to: "/hr/employees",
    icon: Users,
  },
];

function getTodayIsoDate() {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date());
  const values = Object.fromEntries(parts.map(({ type, value }) => [type, value]));
  return `${values.year}-${values.month}-${values.day}`;
}

function getEmployeeRows(records = []) {
  const byEmployee = new Map();

  records.forEach((record) => {
    if (!record?.employeeId) return;
    const existing = byEmployee.get(record.employeeId);
    if (!existing) {
      byEmployee.set(record.employeeId, {
        employeeId: record.employeeId,
        employeeName: record.employeeName || record.employeeId,
        department: record.department || "—",
        attendanceDate: record.attendanceDate,
        checkIn: record.punchedAt,
      });
    } else if (
      record.punchType === "MORNING" &&
      (!existing.checkIn || new Date(record.punchedAt) < new Date(existing.checkIn))
    ) {
      existing.checkIn = record.punchedAt;
    }
  });

  return Array.from(byEmployee.values());
}

export default function HRDashboard() {
  const navigate = useNavigate();
  const [dashboard, setDashboard] = useState(null);
  const [todayRows, setTodayRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const refreshDashboard = useCallback(async () => {
    setLoading(true);
    setError("");

    try {
      const dashboardResponse = await api.get("/api/hr/dashboard");
      const dashboardData = dashboardResponse.data?.dashboard;

      if (!dashboardResponse.data?.success || !dashboardData) {
        throw new Error(
          dashboardResponse.data?.message || "Unable to load HR dashboard data."
        );
      }

      setDashboard(dashboardData);

      const attendanceDate = dashboardData.attendanceDate || getTodayIsoDate();
      const reportResponse = await api.get("/api/hr/attendance/reports", {
        params: {
          fromDate: attendanceDate,
          toDate: attendanceDate,
          page: 0,
          size: 100,
        },
      });

      setTodayRows(getEmployeeRows(reportResponse.data?.records || []));
    } catch (requestError) {
      setError(
        requestError.response?.data?.message ||
        requestError.message ||
        "Unable to load dashboard information. Please try again."
      );
      setDashboard(null);
      setTodayRows([]);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshDashboard();
    window.addEventListener("focus", refreshDashboard);
    window.addEventListener("eams:attendance-updated", refreshDashboard);
    return () => {
      window.removeEventListener("focus", refreshDashboard);
      window.removeEventListener("eams:attendance-updated", refreshDashboard);
    };
  }, [refreshDashboard]);

  const metrics = useMemo(() => {
    const employees = dashboard?.employees || {};
    const attendance = dashboard?.todayAttendance || {};
    const total = Number(employees.totalEmployees || 0);
    const enabled = Number(employees.enabledEmployees || 0);
    const present = Number(attendance.presentToday || 0);
    // The current dashboard API does not provide an approved-leave count.
    const onLeave = 0;
    const absent = Math.max(enabled - present, 0);
    const rate = enabled > 0 ? Math.min(100, Math.round((present / enabled) * 1000) / 10) : 0;

    return {
      total,
      present,
      onLeave,
      absent,
      rate,
      cards: [
        {
          label: "Total employees",
          value: total,
          note: `${Number(employees.enabledEmployees || 0)} active accounts`,
          icon: Users,
          tone: "blue",
        },
        {
          label: "Present today",
          value: present,
          note: `${rate}% of active employees`,
          icon: UserCheck,
          tone: "green",
        },
        {
          label: "On leave",
          value: "—",
          note: "Leave data is not provided by the API",
          icon: CalendarDays,
          tone: "amber",
        },
        {
          label: "Absent today",
          value: absent,
          note: "Active employees without a recorded punch",
          icon: UserX,
          tone: "rose",
        },
      ],
    };
  }, [dashboard]);

  return (
    <HRWorkspaceShell role="HR">
      <style>
        {`
        .hr-dashboard {
          display: flex;
          flex-direction: column;
          gap: 20px;
        }

        .hr-dashboard-date {
          display: inline-flex;
          align-items: center;
          gap: 8px;
          font-size: 13px;
          color: #466057;
          font-weight: 500;
        }

        .hr-demo-label {
          margin-left: 6px;
          padding: 3px 9px;
          border-radius: 999px;
          background: #edf5ef;
          color: #2f6c51;
          font-size: 11px;
          font-weight: 700;
        }

        .hr-stat-grid {
          display: grid;
          grid-template-columns: repeat(4, minmax(0, 1fr));
          gap: 14px;
        }

        .hr-stat-card {
          background: #fff;
          border: 1px solid #e6eeea;
          border-radius: 12px;
          padding: 18px;
          display: flex;
          align-items: flex-start;
          gap: 14px;
        }

        .hr-stat-icon {
          width: 42px;
          height: 42px;
          border-radius: 10px;
          display: grid;
          place-items: center;
          flex-shrink: 0;
        }

        .hr-stat-icon.blue,
        .hr-reminder-icon.blue {
          background: #e6f6f0;
          color: #0f766e;
        }

        .hr-stat-icon.green,
        .hr-reminder-icon.green {
          background: #ecfdf5;
          color: #15803d;
        }

        .hr-stat-icon.amber,
        .hr-reminder-icon.amber {
          background: #fffbeb;
          color: #b45309;
        }

        .hr-stat-icon.rose {
          background: #fff1f2;
          color: #be123c;
        }

        .hr-stat-copy {
          display: flex;
          flex-direction: column;
          min-width: 0;
        }

        .hr-stat-copy span {
          font-size: 12px;
          color: #6b7f76;
          font-weight: 600;
        }

        .hr-stat-copy strong {
          font-family: Manrope, sans-serif;
          font-size: 24px;
          font-weight: 800;
          color: #162e26;
          margin: 4px 0 2px;
        }

        .hr-stat-copy small {
          font-size: 11px;
          color: #82928a;
        }

        .hr-stat-more {
          margin-left: auto;
          color: #93a49c;
        }

        .hr-dashboard-section {
          display: flex;
          flex-direction: column;
          gap: 12px;
        }

        .hr-section-heading {
          display: flex;
          align-items: center;
          justify-content: space-between;
          gap: 12px;
        }

        .hr-section-heading h2 {
          margin: 0;
          font-family: Manrope, sans-serif;
          font-size: 16px;
          font-weight: 700;
          color: #183129;
        }

        .hr-section-heading p {
          margin: 3px 0 0;
          font-size: 12px;
          color: #7b8e85;
        }

        .hr-action-grid {
          display: grid;
          grid-template-columns: repeat(3, minmax(0, 1fr));
          gap: 12px;
        }

        .hr-register-cta {
          display: inline-flex;
          align-items: center;
          gap: 8px;
          padding: 10px 18px;
          border-radius: 10px;
          background: linear-gradient(135deg, #12342d 0%, #059669 100%);
          color: #ffffff;
          font-size: 13px;
          font-weight: 700;
          text-decoration: none;
          box-shadow: 0 6px 16px rgba(18, 52, 45, 0.16);
          white-space: nowrap;
        }

        .hr-register-cta:hover {
          opacity: 0.95;
        }

        .hr-clickable-row {
          cursor: pointer;
          transition: background-color 0.15s ease;
        }

        .hr-clickable-row:hover {
          background-color: #f3f9f5;
        }

        .hr-action-card {
          background: #fff;
          border: 1px solid #e6eeea;
          border-radius: 12px;
          padding: 16px;
          display: flex;
          align-items: center;
          gap: 12px;
          text-decoration: none;
          color: inherit;
          transition: border-color 0.15s ease, box-shadow 0.15s ease;
        }

        .hr-action-card:hover {
          border-color: #9ecbb6;
          box-shadow: 0 6px 16px rgba(18, 52, 45, 0.06);
        }

        .hr-action-icon {
          width: 38px;
          height: 38px;
          border-radius: 9px;
          background: #edf5ef;
          color: #205b46;
          display: grid;
          place-items: center;
          flex-shrink: 0;
        }

        .hr-action-copy {
          display: flex;
          flex-direction: column;
          min-width: 0;
        }

        .hr-action-copy strong {
          font-size: 13px;
          font-weight: 700;
          color: #183129;
        }

        .hr-action-copy small {
          font-size: 11px;
          color: #7b8e85;
          margin-top: 2px;
        }

        .hr-action-arrow {
          margin-left: auto;
          color: #5b7b6d;
          flex-shrink: 0;
        }

        .hr-dashboard-lower {
          display: grid;
          grid-template-columns: 1.65fr 1fr;
          gap: 16px;
          align-items: start;
        }

        .hr-content-panel {
          background: #fff;
          border: 1px solid #e6eeea;
          border-radius: 12px;
          padding: 20px;
          display: flex;
          flex-direction: column;
          gap: 14px;
        }

        .hr-text-link,
        .hr-reminder-link {
          display: inline-flex;
          align-items: center;
          gap: 4px;
          font-size: 12px;
          font-weight: 700;
          color: #205b46;
          text-decoration: none;
        }

        .hr-text-link:hover,
        .hr-reminder-link:hover {
          text-decoration: underline;
        }

        .hr-attendance-bar {
          width: 100%;
          height: 9px;
          border-radius: 999px;
          background: #e9f0ec;
          overflow: hidden;
        }

        .hr-attendance-bar span {
          display: block;
          height: 100%;
          background: #205b46;
          border-radius: 999px;
        }

        .hr-attendance-legend {
          display: flex;
          flex-wrap: wrap;
          gap: 16px;
          font-size: 12px;
          color: #5a6e65;
        }

        .hr-attendance-legend span {
          display: inline-flex;
          align-items: center;
          gap: 6px;
        }

        .hr-attendance-legend i {
          width: 8px;
          height: 8px;
          border-radius: 50%;
          display: inline-block;
        }

        .present-dot {
          background: #205b46;
        }

        .leave-dot {
          background: #d97706;
        }

        .absent-dot {
          background: #e11d48;
        }

        .hr-table-wrap {
          overflow-x: auto;
        }

        .hr-activity-table {
          width: 100%;
          border-collapse: collapse;
          font-size: 13px;
        }

        .hr-activity-table th {
          text-align: left;
          padding: 9px 10px;
          font-size: 11px;
          text-transform: uppercase;
          letter-spacing: 0.04em;
          color: #7b8e85;
          border-bottom: 1px solid #e6eeea;
        }

        .hr-activity-table td {
          padding: 11px 10px;
          border-bottom: 1px solid #f0f5f2;
          color: #20332d;
        }

        .hr-employee-cell {
          display: flex;
          align-items: center;
          gap: 10px;
        }

        .hr-avatar {
          width: 30px;
          height: 30px;
          border-radius: 50%;
          background: #e2f1e6;
          color: #205b46;
          font-size: 11px;
          font-weight: 700;
          display: grid;
          place-items: center;
          flex-shrink: 0;
        }

        .hr-attendance-status {
          display: inline-block;
          padding: 3px 9px;
          border-radius: 999px;
          font-size: 11px;
          font-weight: 700;
          background: #ecfdf5;
          color: #15803d;
        }

        .hr-dashboard-message {
          display: flex;
          align-items: center;
          gap: 9px;
          padding: 12px;
          border-radius: 9px;
          background: #fff7ed;
          color: #9a3412;
          font-size: 13px;
        }

        .hr-empty {
          padding: 22px 10px;
          text-align: center;
          color: #7b8e85;
          font-size: 13px;
        }

        .hr-reminder-item {
          display: flex;
          align-items: flex-start;
          gap: 12px;
          padding: 10px 12px;
          border-radius: 10px;
          background: #f8fbf9;
          border: 1px solid #ebf2ee;
        }

        .hr-reminder-icon {
          width: 34px;
          height: 34px;
          border-radius: 8px;
          display: grid;
          place-items: center;
          flex-shrink: 0;
        }

        .hr-reminder-item strong {
          display: block;
          font-size: 13px;
          color: #183129;
        }

        .hr-reminder-item small {
          display: block;
          font-size: 11px;
          color: #7b8e85;
          margin-top: 2px;
        }

        .hr-dashboard-footnote {
          margin: 0;
          font-size: 11px;
          color: #82928a;
        }

        .hr-refresh {
          display: inline-flex;
          align-items: center;
          gap: 6px;
          border: 1px solid #dce8e1;
          background: #fff;
          color: #205b46;
          padding: 7px 10px;
          border-radius: 8px;
          cursor: pointer;
          font-size: 12px;
          font-weight: 600;
        }

        @media (max-width: 1100px) {
          .hr-stat-grid,
          .hr-action-grid {
            grid-template-columns: repeat(2, minmax(0, 1fr));
          }

          .hr-dashboard-lower {
            grid-template-columns: 1fr;
          }
        }

        @media (max-width: 600px) {
          .hr-stat-grid,
          .hr-action-grid {
            grid-template-columns: 1fr;
          }
        }
      `}
      </style>

      <div className="hr-dashboard">
    <PageTitle
      eyebrow="HUMAN RESOURCES"
      title="HR dashboard"
      subtitle="Monitor your workforce, register employees, and review daily attendance."
      action={
        <Link to="/hr/register" className="hr-register-cta">
          <UserPlus size={16} />
          Register Employee
        </Link>
      }
    />

    <div className="hr-dashboard-date">
      <CalendarDays size={16} />
      <span>{todayLabel()}</span>
      <span className="hr-demo-label">Live HR overview</span>
      <button className="hr-refresh" type="button" onClick={refreshDashboard} disabled={loading}>
        <RefreshCw size={14} /> {loading ? "Refreshing..." : "Refresh"}
      </button>
    </div>

    {error && (
      <div className="hr-dashboard-message" role="alert">
        <AlertCircle size={17} />
        <span>{error}</span>
      </div>
    )}

    <section className="hr-stat-grid" aria-label="Employee summary">
      {metrics.cards.map(({ label, value, note, icon: Icon, tone }) => (
        <article className="hr-stat-card" key={label}>
          <div className={`hr-stat-icon ${tone}`}><Icon size={21} /></div>
          <div className="hr-stat-copy">
            <span>{label}</span>
            <strong>{loading ? "…" : value}</strong>
            <small>{note}</small>
          </div>
          <MoreHorizontal className="hr-stat-more" size={19} />
        </article>
      ))}
    </section>

    <section className="hr-dashboard-section">
      <div className="hr-section-heading">
        <div><h2>Quick actions</h2><p>Common tasks for your HR workspace</p></div>
      </div>
      <div className="hr-action-grid">
        {quickActions.map(({ title, description, to, icon: Icon }) => (
          <Link className="hr-action-card" to={to} key={title}>
            <span className="hr-action-icon"><Icon size={20} /></span>
            <span className="hr-action-copy"><strong>{title}</strong><small>{description}</small></span>
            <ArrowUpRight className="hr-action-arrow" size={18} />
          </Link>
        ))}
      </div>
    </section>

    <section className="hr-dashboard-lower">
      <article className="hr-content-panel hr-attendance-panel">
        <div className="hr-section-heading">
          <div><h2>Today&apos;s attendance</h2><p>Employees with attendance punches recorded today</p></div>
          <Link to="/hr/reports" className="hr-text-link">View all <ArrowUpRight size={15} /></Link>
        </div>

        <div className="hr-attendance-bar" aria-label={`${metrics.rate}% present`}>
          <span style={{ width: `${metrics.rate}%` }} />
        </div>
        <div className="hr-attendance-legend">
          <span><i className="present-dot" /> Present <b>{loading ? "…" : metrics.present}</b></span>
          <span><i className="leave-dot" /> On leave <b>—</b></span>
          <span><i className="absent-dot" /> No punch <b>{loading ? "…" : metrics.absent}</b></span>
        </div>

        <div className="hr-table-wrap">
          <table className="hr-activity-table">
            <thead><tr><th>Employee</th><th>Department</th><th>First punch</th><th>Status</th></tr></thead>
            <tbody>
              {loading ? (
                <tr><td colSpan="4" className="hr-empty">Loading attendance records…</td></tr>
              ) : todayRows.length === 0 ? (
                <tr><td colSpan="4" className="hr-empty">No attendance punches have been recorded today.</td></tr>
              ) : todayRows.slice(0, 8).map((item) => (
                <tr
                  key={item.employeeId}
                  className="hr-clickable-row"
                  onClick={() => navigate(`/hr/employees/${encodeURIComponent(String(item.employeeId))}`)}
                  title={`Open ${item.employeeName}'s profile`}
                  style={{ cursor: "pointer" }}
                >
                  <td><div className="hr-employee-cell"><span className="hr-avatar">{getInitials(item.employeeName, item.employeeId)}</span><strong>{item.employeeName}</strong></div></td>
                  <td>{item.department}</td>
                  <td>{formatTime(item.checkIn)}</td>
                  <td><span className="hr-attendance-status">Present</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <p className="hr-dashboard-footnote"><Clock3 size={13} /> Attendance records are loaded from the HR attendance reports API.</p>
      </article>

      <aside className="hr-content-panel hr-notice-panel">
        <div className="hr-section-heading"><div><h2>HR reminders</h2><p>Items to review today</p></div></div>
        <div className="hr-reminder-item"><span className="hr-reminder-icon green"><UserPlus size={18} /></span><div><strong>Onboard new employees</strong><small>Provision profile, login email and password</small></div></div>
        <div className="hr-reminder-item"><span className="hr-reminder-icon blue"><ClipboardList size={18} /></span><div><strong>Verify attendance</strong><small>Review late logins and missing check-ins</small></div></div>
        <div className="hr-reminder-item"><span className="hr-reminder-icon amber"><ShieldCheck size={18} /></span><div><strong>Audit shift punctuality</strong><small>Review recorded punch timing statuses</small></div></div>
        <Link to="/hr/register" className="hr-reminder-link">Register new employee <ArrowUpRight size={15} /></Link>
      </aside>
    </section>
    <p className="hr-dashboard-footnote">Dashboard totals come from persisted employee accounts and today&apos;s attendance records returned by the backend.</p>
  </div>
    </HRWorkspaceShell >
  );
}
