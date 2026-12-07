import { Link } from "react-router-dom";
import {
  Users,
  UserCheck,
  CalendarDays,
  UserX,
  ArrowUpRight,
  ClipboardList,
  FileBarChart,
  ShieldCheck,
  Clock3,
  MoreHorizontal,
} from "lucide-react";
import ModuleShell from "../../components/ModuleShell";
import PageTitle from "../../components/PageTitle";

const summaryCards = [
  {
    label: "Total employees",
    value: "128",
    note: "Across all departments",
    icon: Users,
    tone: "blue",
  },
  {
    label: "Present today",
    value: "112",
    note: "87.5% of employees",
    icon: UserCheck,
    tone: "green",
  },
  {
    label: "On leave",
    value: "09",
    note: "Approved leave",
    icon: CalendarDays,
    tone: "amber",
  },
  {
    label: "Absent today",
    value: "07",
    note: "Requires review",
    icon: UserX,
    tone: "rose",
  },
];

const recentActivity = [
  { initials: "AK", name: "Arun Kumar", department: "Engineering", time: "09:02 AM", status: "Present" },
  { initials: "SP", name: "Sneha Patel", department: "Human Resources", time: "09:08 AM", status: "Present" },
  { initials: "RV", name: "Rahul Verma", department: "Finance", time: "—", status: "On leave" },
  { initials: "DM", name: "Divya Menon", department: "Operations", time: "—", status: "Absent" },
];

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
  return (
    <ModuleShell role="HR">
      <div className="hr-dashboard">
        <PageTitle
          eyebrow="HUMAN RESOURCES"
          title="HR dashboard"
          subtitle="Monitor your workforce and manage daily HR activities."
        />

        <div className="hr-dashboard-date">
          <CalendarDays size={16} />
          <span>{todayLabel()}</span>
          <span className="hr-demo-label">Demo overview</span>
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
                <h2>Today's attendance</h2>
                <p>Illustrative attendance records</p>
              </div>
              <Link to="/hr/monitoring" className="hr-text-link">View all <ArrowUpRight size={15} /></Link>
            </div>

            <div className="hr-attendance-bar" aria-label="87.5 percent present">
              <span style={{ width: "87.5%" }} />
            </div>
            <div className="hr-attendance-legend">
              <span><i className="present-dot" /> Present <b>112</b></span>
              <span><i className="leave-dot" /> On leave <b>9</b></span>
              <span><i className="absent-dot" /> Absent <b>7</b></span>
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
                  {recentActivity.map((item) => (
                    <tr key={item.name}>
                      <td>
                        <div className="hr-employee-cell">
                          <span className="hr-avatar">{item.initials}</span>
                          <strong>{item.name}</strong>
                        </div>
                      </td>
                      <td>{item.department}</td>
                      <td>{item.time}</td>
                      <td><span className={`hr-attendance-status ${item.status.toLowerCase().replace(" ", "-")}`}>{item.status}</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <p className="hr-demo-note"><Clock3 size={14} /> Sample records for frontend preview. Live attendance requires backend data.</p>
          </article>

          <aside className="hr-content-panel hr-notice-panel">
            <div className="hr-section-heading">
              <div>
                <h2>HR reminders</h2>
                <p>Items to review today</p>
              </div>
            </div>
            <div className="hr-reminder-item">
              <span className="hr-reminder-icon amber"><CalendarDays size={18} /></span>
              <div><strong>Review leave requests</strong><small>Check pending employee leave requests</small></div>
            </div>
            <div className="hr-reminder-item">
              <span className="hr-reminder-icon blue"><ClipboardList size={18} /></span>
              <div><strong>Verify attendance</strong><small>Review missing or incomplete check-ins</small></div>
            </div>
            <div className="hr-reminder-item">
              <span className="hr-reminder-icon green"><ShieldCheck size={18} /></span>
              <div><strong>Review access</strong><small>Confirm employee role permissions</small></div>
            </div>
            <Link to="/hr/access" className="hr-reminder-link">Open access management <ArrowUpRight size={15} /></Link>
          </aside>
        </section>
        <p className="hr-dashboard-footnote">Dashboard figures and employee activity above are sample frontend data, not live company records.</p>
      </div>
    </ModuleShell>
  );
}
