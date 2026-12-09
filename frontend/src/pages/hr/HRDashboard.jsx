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
} from "lucide-react";
import {
  format12HourTime,
  getLocalIsoDate,
  getMergedDailyAttendance,
  listKnownEmployees,
} from "../../services/attendanceLedger";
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

const quickActions = [
  {
    title: "Manage employees",
    description: "View employee records and details",
    to: "/hr/employees",
    icon: Users,
  },
  {
    title: "Attendance monitoring",
    description: "Review daily attendance and filters",
    to: "/hr/monitoring",
    icon: ClipboardList,
  },
  {
    title: "Attendance reports",
    description: "Review attendance summaries",
    to: "/hr/reports",
    icon: FileBarChart,
  },
  {
    title: "Access & permissions",
    description: "Review roles and access settings",
    to: "/hr/access",
    icon: ShieldCheck,
  },
];

function todayLabel() {
  return new Intl.DateTimeFormat("en-IN", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(new Date());
}

export default function HRDashboard() {
  const navigate = useNavigate();
  const [todayRows, setTodayRows] = useState(() =>
    getMergedDailyAttendance({ date: getLocalIsoDate() })
  );
  const [knownEmployees, setKnownEmployees] = useState(() => listKnownEmployees());

  const refreshTodayBoard = useCallback(() => {
    setTodayRows(getMergedDailyAttendance({ date: getLocalIsoDate() }));
    setKnownEmployees(listKnownEmployees());
  }, []);

  useEffect(() => {
    refreshTodayBoard();
    window.addEventListener("eams:attendance-updated", refreshTodayBoard);
    window.addEventListener("storage", refreshTodayBoard);
    window.addEventListener("focus", refreshTodayBoard);
    return () => {
      window.removeEventListener("eams:attendance-updated", refreshTodayBoard);
      window.removeEventListener("storage", refreshTodayBoard);
      window.removeEventListener("focus", refreshTodayBoard);
    };
  }, [refreshTodayBoard]);

  const { presentCount, onLeaveCount, absentCount, attendanceRate, summaryCards } = useMemo(() => {
    const present = todayRows.filter(
      (r) => String(r.status).toUpperCase() === "PRESENT"
    ).length;
    const onLeave = todayRows.filter(
      (r) => String(r.status).toUpperCase() === "ON_LEAVE" || String(r.status).toUpperCase() === "ON LEAVE"
    ).length;
    const absent = todayRows.filter(
      (r) => !["PRESENT", "ON_LEAVE", "ON LEAVE"].includes(String(r.status).toUpperCase())
    ).length;
    const totalEmployees = Math.max(knownEmployees.length, todayRows.length);
    const rate = totalEmployees > 0 ? Math.round((present / totalEmployees) * 1000) / 10 : 0;

    return {
      presentCount: present,
      onLeaveCount: onLeave,
      absentCount: absent,
      attendanceRate: rate,
      summaryCards: [
        {
          label: "Total employees",
          value: String(totalEmployees).padStart(2, "0"),
          note: "Registered & tracked today",
          icon: Users,
          tone: "blue",
        },
        {
          label: "Present today",
          value: String(present).padStart(2, "0"),
          note: `${rate}% attendance today`,
          icon: UserCheck,
          tone: "green",
        },
        {
          label: "On leave",
          value: String(onLeave).padStart(2, "0"),
          note: "Approved leave",
          icon: CalendarDays,
          tone: "amber",
        },
        {
          label: "Absent today",
          value: String(absent).padStart(2, "0"),
          note: "Not checked in yet",
          icon: UserX,
          tone: "rose",
        },
      ],
    };
  }, [todayRows, knownEmployees]);

  return (
    <HRWorkspaceShell role="HR">
      <style>{`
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
          background: #ffffff;
          border: 1px solid #e6eeea;
          border-radius: 12px;
          padding: 18px;
          display: flex;
          align-items: flex-start;
          gap: 14px;
          position: relative;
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
          background: #eff6ff;
          color: #1d4ed8;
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
          grid-template-columns: repeat(4, minmax(0, 1fr));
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
          background: #ffffff;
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
          background: #ffffff;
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
        }
        .hr-attendance-status.present {
          background: #ecfdf5;
          color: #15803d;
        }
        .hr-attendance-status.on-leave {
          background: #fffbeb;
          color: #b45309;
        }
        .hr-attendance-status.absent {
          background: #fff1f2;
          color: #be123c;
        }
        .hr-demo-note {
          margin: 0;
          display: inline-flex;
          align-items: center;
          gap: 6px;
          font-size: 11px;
          color: #7b8e85;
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
      `}</style>

      <div className="hr-dashboard">
        <PageTitle
          eyebrow="HUMAN RESOURCES"
          title="HR dashboard"
          subtitle="Monitor your workforce and manage daily HR activities."
        />

        <div className="hr-dashboard-date">
          <CalendarDays size={16} />
          <span>{todayLabel()}</span>
          <span className="hr-demo-label">HR overview</span>
        </div>

        <section className="hr-stat-grid" aria-label="Employee summary">
          {summaryCards.map(({ label, value, note, icon: Icon, tone }) => (
            <article className="hr-stat-card" key={label}>
              <div className={`hr-stat-icon ${tone}`}>
                <Icon size={21} />
              </div>
              <div className="hr-stat-copy">
                <span>{label}</span>
                <strong>{value}</strong>
                <small>{note}</small>
              </div>
              <MoreHorizontal className="hr-stat-more" size={19} />
            </article>
          ))}
        </section>

        <section className="hr-dashboard-section">
          <div className="hr-section-heading">
            <div>
              <h2>Quick actions</h2>
              <p>Common tasks for your HR workspace</p>
            </div>
          </div>
          <div className="hr-action-grid">
            {quickActions.map(({ title, description, to, icon: Icon }) => (
              <Link className="hr-action-card" to={to} key={title}>
                <span className="hr-action-icon"><Icon size={20} /></span>
                <span className="hr-action-copy">
                  <strong>{title}</strong>
                  <small>{description}</small>
                </span>
                <ArrowUpRight className="hr-action-arrow" size={18} />
              </Link>
            ))}
          </div>
        </section>

        <section className="hr-dashboard-lower">
          <article className="hr-content-panel hr-attendance-panel">
            <div className="hr-section-heading">
              <div>
                <h2>Today&apos;s attendance</h2>
                <p>Illustrative attendance records</p>
              </div>
              <Link to="/hr/reports" className="hr-text-link">View all <ArrowUpRight size={15} /></Link>
            </div>

            <div className="hr-attendance-bar" aria-label={`${attendanceRate} percent present`}>
              <span style={{ width: `${attendanceRate}%` }} />
            </div>
            <div className="hr-attendance-legend">
              <span><i className="present-dot" /> Present <b>{presentCount}</b></span>
              <span><i className="leave-dot" /> On leave <b>{onLeaveCount}</b></span>
              <span><i className="absent-dot" /> Absent <b>{absentCount}</b></span>
            </div>

            <div className="hr-table-wrap">
              <table className="hr-activity-table">
                <thead>
                  <tr>
                    <th>Employee</th>
                    <th>Department</th>
                    <th>Check-in</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {todayRows.map((item) => {
                    const normalizedStatus = String(item.status).toUpperCase();
                    const isPresent = normalizedStatus === "PRESENT";
                    const isOnLeave = normalizedStatus === "ON_LEAVE" || normalizedStatus === "ON LEAVE";
                    const displayStatus = isPresent ? "Present" : isOnLeave ? "On leave" : "Absent";
                    return (
                      <tr
                        key={`${item.employeeId}-${item.attendanceDate}`}
                        className="hr-clickable-row"
                        onClick={() =>
                          navigate(
                            `/hr/employees/${encodeURIComponent(String(item.employeeId))}`,
                            {
                              state: {
                                employee: {
                                  employeeId: String(item.employeeId),
                                  employeeName: item.employeeName,
                                  department: item.department,
                                  email: item.email,
                                  phoneNumber: item.phoneNumber,
                                },
                              },
                            }
                          )
                        }
                        title={`Open ${item.employeeName}'s profile`}
                      >
                        <td>
                          <div className="hr-employee-cell">
                            <span className="hr-avatar">
                              {getInitials(item.employeeName, item.employeeId)}
                            </span>
                            <strong>{item.employeeName}</strong>
                          </div>
                        </td>
                        <td>{item.department}</td>
                        <td>{format12HourTime(item.checkIn)}</td>
                        <td>
                          <span
                            className={`hr-attendance-status ${
                              isPresent ? "present" : isOnLeave ? "on-leave" : "absent"
                            }`}
                          >
                            {displayStatus}
                          </span>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <p className="hr-demo-note">
              <Clock3 size={14} /> Reflects live Employee Portal punches + registered employees.
              Click any employee row to view their profile.
            </p>
          </article>

          <aside className="hr-content-panel hr-notice-panel">
            <div className="hr-section-heading">
              <div>
                <h2>HR reminders</h2>
                <p>Items to review today</p>
              </div>
            </div>
            <div className="hr-reminder-item">
              <span className="hr-reminder-icon green"><UserPlus size={18} /></span>
              <div><strong>Onboard new employees</strong><small>Provision profile, login email & password</small></div>
            </div>
            <div className="hr-reminder-item">
              <span className="hr-reminder-icon blue"><ClipboardList size={18} /></span>
              <div><strong>Verify attendance</strong><small>Review late logins and missing check-ins</small></div>
            </div>
            <div className="hr-reminder-item">
              <span className="hr-reminder-icon amber"><ShieldCheck size={18} /></span>
              <div><strong>Audit shift punctuality</strong><small>Track 09:00 AM – 06:00 PM compliance</small></div>
            </div>
            <Link to="/hr/register" className="hr-reminder-link">Register new employee <ArrowUpRight size={15} /></Link>
          </aside>
        </section>
        <p className="hr-dashboard-footnote">Dashboard figures are calculated from the attendance and employee records currently available in this workspace.</p>
      </div>
    </HRWorkspaceShell>
  );
}
