import { useEffect, useMemo, useRef, useState } from "react";
import { useLocation, useNavigate, useParams } from "react-router-dom";
import {
  ArrowLeft,
  Building2,
  CalendarDays,
  Camera,
  Check,
  Clock3,
  Edit3,
  Lock,
  Mail,
  MapPin,
  Phone,
  ShieldCheck,
  Trash2,
  UserCheck,
  UserX,
} from "lucide-react";
import {
  extractApiErrorMessage,
  groupPunchesByDate,
} from "../../services/attendanceApi";
import {
  fetchHrEmployeeAttendance,
  fetchHrEmployeeById,
  updateEmployeeActiveStatus,
} from "../../services/employeeApi";
import {
  EmployeeShell,
  formatDurationMs,
  getEmployeeStorageKey,
  getTodayIsoDate,
  loadEmployeeWorkspace,
  readEmployeeAttendanceHistory,
  readStoredEmployee,
  readTodayAttendance,
} from "./EmployeeAttendance";
import HRWorkspaceShell from "../hr/HRWorkspaceShell";
import { readProvisionedEmployees } from "../hr/EmployeeRegistration";

const HR_SAMPLE_DIRECTORY = {
  "1": {
    employeeId: "1",
    employeeName: "Manoj Kumar",
    email: "manoj.kumar@company.com",
    phoneNumber: "9876543210",
    department: "Engineering",
    designation: "Software Engineer",
    workLocation: "Bengaluru HQ",
    shiftTiming: "09:00 AM – 06:00 PM",
    joinedDate: "March 2024",
    bio: "Full-stack engineer contributing to EAMS attendance systems and workforce services.",
  },
  "2": {
    employeeId: "2",
    employeeName: "Sneha Patel",
    email: "sneha.patel@company.com",
    phoneNumber: "9820112233",
    department: "Human Resources",
    designation: "HR Specialist",
    workLocation: "Bengaluru HQ",
    shiftTiming: "09:00 AM – 06:00 PM",
    joinedDate: "January 2024",
    bio: "Manages onboarding, credential provisioning, and attendance policy compliance.",
  },
  "3": {
    employeeId: "3",
    employeeName: "Rahul Verma",
    email: "rahul.verma@company.com",
    phoneNumber: "9811445566",
    department: "Finance",
    designation: "Financial Analyst",
    workLocation: "Mumbai Regional Office",
    shiftTiming: "09:00 AM – 06:00 PM",
    joinedDate: "July 2023",
    bio: "Handles payroll reconciliation, monthly attendance summaries, and budgeting.",
  },
  "4": {
    employeeId: "4",
    employeeName: "Divya Menon",
    email: "divya.menon@company.com",
    phoneNumber: "9845098765",
    department: "Operations",
    designation: "Operations Lead",
    workLocation: "Bengaluru HQ",
    shiftTiming: "09:00 AM – 06:00 PM",
    joinedDate: "November 2023",
    bio: "Oversees shift planning, daily operations coverage, and team readiness.",
  },
};

const EMPLOYEE_EDITABLE_FIELDS = new Set(["phoneNumber", "bio"]);
const HR_LOCKED_FIELDS = new Set([
  "employeeId",
  "email",
  "employeeName",
  "department",
  "designation",
  "workLocation",
  "shiftTiming",
]);

const VALIDATORS = {
  phoneNumber(raw) {
    const val = String(raw || "").replace(/\s+/g, "").trim();
    if (!val) return "Phone number is required.";
    if (!/^\+?[0-9]{10,15}$/.test(val)) {
      return "Enter 10 to 15 digits (may start with + country code).";
    }
    return "";
  },
};

const EDIT_FIELDS = [
  { name: "employeeName", label: "Full Name", type: "text", maxLength: 100, locked: true },
  { name: "employeeId", label: "Employee ID", type: "text", maxLength: 50, locked: true },
  { name: "email", label: "Portal Login Email", type: "email", maxLength: 150, locked: true },
  {
    name: "phoneNumber",
    label: "Phone Number",
    type: "tel",
    required: true,
    inputMode: "tel",
    maxLength: 16,
    locked: false,
  },
  { name: "department", label: "Department", type: "text", maxLength: 100, locked: true },
  { name: "designation", label: "Designation", type: "text", maxLength: 100, locked: true },
  { name: "workLocation", label: "Work Location", type: "text", maxLength: 100, locked: true },
  { name: "shiftTiming", label: "Shift Timing", type: "text", maxLength: 60, locked: true },
];

const MAX_AVATAR_BYTES = 2 * 1024 * 1024;
const ALLOWED_IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];
const SHIFT_TARGET_MS = 9 * 60 * 60 * 1000;

function parseIsoDateLocal(isoDate) {
  if (!isoDate) return null;
  const parts = String(isoDate).split("-").map(Number);
  if (parts.length !== 3 || parts.some((n) => !Number.isFinite(n))) return null;
  return new Date(parts[0], parts[1] - 1, parts[2]);
}

function toIsoDateLocal(dt) {
  const y = dt.getFullYear();
  const m = String(dt.getMonth() + 1).padStart(2, "0");
  const d = String(dt.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function getProfilePrefsKey(employee) {
  return `eams_profile_prefs_${getEmployeeStorageKey(employee)}`;
}

function readLocalProfilePrefs(employee) {
  try {
    const raw = localStorage.getItem(getProfilePrefsKey(employee));
    const parsed = raw ? JSON.parse(raw) : null;
    return parsed && typeof parsed === "object" ? parsed : {};
  } catch {
    return {};
  }
}

function writeLocalProfilePrefs(employee, prefs) {
  try {
    localStorage.setItem(
      getProfilePrefsKey(employee),
      JSON.stringify({
        phoneNumber: prefs.phoneNumber || "",
        bio: prefs.bio || "",
        avatarUrl: prefs.avatarUrl || "",
      })
    );
  } catch {
    // Ignore storage quota errors.
  }
}

function computeAttendanceDonutCharts(dayRecords = [], range = {}) {
  const todayIso = getTodayIsoDate();
  const endDt = parseIsoDateLocal(range.toDate) || parseIsoDateLocal(todayIso) || new Date();
  let windowStartDt = parseIsoDateLocal(range.fromDate);
  if (!windowStartDt) {
    windowStartDt = new Date(endDt.getTime());
    windowStartDt.setDate(windowStartDt.getDate() - 29);
  }

  const presentDates = new Set();
  let earliestPresentIso = null;
  for (const row of dayRecords) {
    if (
      row?.date &&
      (row.checkInTime || row.lunchOutTime || row.lunchInTime || row.checkOutTime)
    ) {
      presentDates.add(row.date);
      if (!earliestPresentIso || row.date < earliestPresentIso) {
        earliestPresentIso = row.date;
      }
    }
  }

  let workedDays = 0;
  let absentWeekdays = 0;
  let weekendDays = 0;

  if (presentDates.size > 0) {
    const earliestDt = parseIsoDateLocal(earliestPresentIso);
    const startDt =
      earliestDt && earliestDt > windowStartDt ? earliestDt : windowStartDt;

    const cursor = new Date(startDt.getTime());
    let guard = 0;
    while (cursor <= endDt && guard < 366) {
      const iso = toIsoDateLocal(cursor);
      const dayOfWeek = cursor.getDay();
      const isWeekend = dayOfWeek === 0 || dayOfWeek === 6;

      if (presentDates.has(iso)) {
        workedDays += 1;
      } else if (isWeekend) {
        weekendDays += 1;
      } else {
        absentWeekdays += 1;
      }

      cursor.setDate(cursor.getDate() + 1);
      guard += 1;
    }
  }

  const totalWorkdays = workedDays + absentWeekdays;
  const attendancePct =
    totalWorkdays > 0 ? Math.round((workedDays / totalWorkdays) * 1000) / 10 : 0;

  let trackedDaysCount = 0;
  let totalWorkedMs = 0;
  let totalLunchMs = 0;
  const nowMs = Date.now();

  for (const row of dayRecords) {
    if (!row?.checkInTime) continue;
    const isToday = row.date === todayIso;
    if (!row.checkOutTime && !isToday) continue;

    const startMs = new Date(row.checkInTime).getTime();
    const endMs = row.checkOutTime ? new Date(row.checkOutTime).getTime() : nowMs;
    if (!Number.isFinite(startMs) || !Number.isFinite(endMs) || endMs <= startMs) continue;

    let lunchMs = 0;
    if (row.lunchOutTime) {
      const lStart = new Date(row.lunchOutTime).getTime();
      const lEnd = row.lunchInTime ? new Date(row.lunchInTime).getTime() : endMs;
      if (Number.isFinite(lStart) && Number.isFinite(lEnd) && lEnd > lStart) {
        lunchMs = lEnd - lStart;
      }
    }

    const netMs = Math.max(0, endMs - startMs - lunchMs);
    totalWorkedMs += netMs;
    totalLunchMs += lunchMs;
    trackedDaysCount += 1;
  }

  const avgWorkedMs = trackedDaysCount > 0 ? Math.round(totalWorkedMs / trackedDaysCount) : 0;
  const avgLunchMs = trackedDaysCount > 0 ? Math.round(totalLunchMs / trackedDaysCount) : 0;
  const remainingMs = Math.max(0, SHIFT_TARGET_MS - avgWorkedMs - avgLunchMs);
  const activePct =
    trackedDaysCount > 0
      ? Math.min(100, Math.round((avgWorkedMs / SHIFT_TARGET_MS) * 1000) / 10)
      : 0;

  return [
    {
      title: "Attendance Breakdown (Since First Punch)",
      defaultValue: `${attendancePct}%`,
      defaultCaption:
        totalWorkdays > 0
          ? `${workedDays}/${totalWorkdays} work day${totalWorkdays === 1 ? "" : "s"}`
          : "No punches logged yet",
      segments: [
        {
          key: "worked",
          label: "Worked Days",
          value: workedDays,
          displayValue: `${workedDays} day${workedDays === 1 ? "" : "s"}`,
          color: "#059669",
        },
        {
          key: "absent",
          label: "Absent Days",
          value: absentWeekdays,
          displayValue: `${absentWeekdays} day${absentWeekdays === 1 ? "" : "s"}`,
          color: "#d97706",
        },
        {
          key: "off",
          label: "Weekends / Off",
          value: weekendDays,
          displayValue: `${weekendDays} day${weekendDays === 1 ? "" : "s"}`,
          color: "#94a3b8",
        },
      ],
    },
    {
      title: "Avg. Working Hours (9h Shift)",
      defaultValue: formatDurationMs(avgWorkedMs),
      defaultCaption: trackedDaysCount > 0 ? `${activePct}% of 9h shift` : "No punches logged",
      segments: [
        {
          key: "active",
          label: "Worked Hours",
          value: avgWorkedMs / 3600000,
          displayValue: formatDurationMs(avgWorkedMs),
          color: "#059669",
        },
        {
          key: "break",
          label: "Lunch Break",
          value: avgLunchMs / 3600000,
          displayValue: formatDurationMs(avgLunchMs),
          color: "#94a3b8",
        },
        {
          key: "shortfall",
          label: "Remaining",
          value: remainingMs / 3600000,
          displayValue: formatDurationMs(remainingMs),
          color: "#d97706",
        },
      ],
    },
  ];
}

function DoughnutMetric({ title, defaultValue, defaultCaption, segments }) {
  const [activeKey, setActiveKey] = useState(null);
  const size = 104;
  const strokeWidth = 11;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const total = segments.reduce((sum, item) => sum + item.value, 0);
  const gapLength = segments.filter((s) => s.value > 0).length > 1 ? 3 : 0;

  let cumulative = 0;
  const arcs = segments.map((seg) => {
    const rawLength = total > 0 ? (seg.value / total) * circumference : 0;
    const arcLength = seg.value > 0 ? Math.max(2, rawLength - gapLength) : 0;
    const dashOffset = -cumulative;
    cumulative += rawLength;
    const pct = total > 0 ? ((seg.value / total) * 100).toFixed(1) : "0.0";
    return { ...seg, arcLength, dashOffset, pct };
  });

  const activeSegment = arcs.find((seg) => seg.key === activeKey);
  const centerValue = activeSegment ? activeSegment.displayValue : defaultValue;
  const centerCaption = activeSegment ? `${activeSegment.pct}%` : defaultCaption;

  return (
    <div
      style={{
        background: "#f8fbf9",
        border: "1px solid #e6eeea",
        borderRadius: 12,
        padding: 14,
      }}
    >
      <div
        style={{
          fontSize: 12,
          fontWeight: 700,
          color: "#183129",
          marginBottom: 12,
        }}
      >
        {title}
      </div>

      <div style={{ display: "flex", alignItems: "center", gap: 14, flexWrap: "wrap" }}>
        <div style={{ position: "relative", width: size, height: size, flexShrink: 0 }}>
          <svg
            width={size}
            height={size}
            viewBox={`0 0 ${size} ${size}`}
            role="img"
            aria-label={`${title}: ${defaultValue}`}
          >
            <circle
              cx={size / 2}
              cy={size / 2}
              r={radius}
              fill="none"
              stroke="#e2ece6"
              strokeWidth={strokeWidth}
            />
            {arcs
              .filter((seg) => seg.value > 0)
              .map((seg) => {
                const isActive = activeKey === seg.key;
                const isDimmed = activeKey !== null && !isActive;
                return (
                  <circle
                    key={seg.key}
                    cx={size / 2}
                    cy={size / 2}
                    r={radius}
                    fill="none"
                    stroke={seg.color}
                    strokeWidth={isActive ? strokeWidth + 2 : strokeWidth}
                    strokeDasharray={`${seg.arcLength} ${circumference - seg.arcLength}`}
                    strokeDashoffset={seg.dashOffset}
                    strokeLinecap="butt"
                    transform={`rotate(-90 ${size / 2} ${size / 2})`}
                    style={{
                      opacity: isDimmed ? 0.35 : 1,
                      cursor: "pointer",
                      transition: "opacity 0.15s ease, stroke-width 0.15s ease",
                    }}
                    onMouseEnter={() => setActiveKey(seg.key)}
                    onMouseLeave={() => setActiveKey(null)}
                  />
                );
              })}
          </svg>
          <div
            style={{
              position: "absolute",
              inset: 0,
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              justifyContent: "center",
              pointerEvents: "none",
            }}
          >
            <span
              style={{
                fontSize: 14,
                fontWeight: 800,
                color: activeSegment ? activeSegment.color : "#12342d",
              }}
            >
              {centerValue}
            </span>
            <span style={{ fontSize: 10, color: "#6b7f76", fontWeight: 600 }}>
              {centerCaption}
            </span>
          </div>
        </div>

        <ul
          style={{
            listStyle: "none",
            margin: 0,
            padding: 0,
            flex: 1,
            minWidth: 130,
            display: "grid",
            gap: 6,
          }}
        >
          {arcs.map((seg) => (
            <li
              key={seg.key}
              onMouseEnter={() => setActiveKey(seg.key)}
              onMouseLeave={() => setActiveKey(null)}
              style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                gap: 8,
                fontSize: 12,
                cursor: "pointer",
                padding: "3px 6px",
                borderRadius: 6,
                background: activeKey === seg.key ? "#ffffff" : "transparent",
              }}
            >
              <span style={{ display: "inline-flex", alignItems: "center", gap: 6, color: "#466057" }}>
                <span
                  style={{
                    width: 8,
                    height: 8,
                    borderRadius: "50%",
                    background: seg.color,
                  }}
                />
                {seg.label}
              </span>
              <strong style={{ color: "#162e26" }}>{seg.displayValue}</strong>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

function getInitials(name) {
  return (name || "E")
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || "")
    .join("");
}

function getShiftStatusMeta(attendance) {
  if (!attendance || !attendance.checkInTime) {
    return {
      label: "Not Checked In",
      bg: "#f1f5f9",
      color: "#475569",
      border: "#cbd5e1",
    };
  }
  if (attendance.checkOutTime) {
    return {
      label: "Day Completed",
      bg: "#eff6ff",
      color: "#1d4ed8",
      border: "#bfdbfe",
    };
  }
  if (attendance.lunchOutTime && !attendance.lunchInTime) {
    return {
      label: "On Lunch Break",
      bg: "#fffbeb",
      color: "#b45309",
      border: "#fde68a",
    };
  }
  return {
    label: "Working",
    bg: "#ecfdf5",
    color: "#065f46",
    border: "#a7f3d0",
  };
}

function resolveEmployeeProfile({ viewMode, routeEmployeeId, locationState }) {
  if (viewMode === "hr" && routeEmployeeId) {
    const key = decodeURIComponent(routeEmployeeId);
    const provisioned = readProvisionedEmployees().find(
      (item) => String(item.employeeId).toLowerCase() === key.toLowerCase()
    );
    const sample = HR_SAMPLE_DIRECTORY[key];
    const fromState = locationState?.employee;
    return {
      employeeId: key,
      employeeName:
        fromState?.employeeName ||
        provisioned?.employeeName ||
        sample?.employeeName ||
        `Employee ${key}`,
      email:
        fromState?.email ||
        provisioned?.email ||
        sample?.email ||
        `employee.${key.toLowerCase()}@company.com`,
      phoneNumber:
        fromState?.phoneNumber ||
        provisioned?.phoneNumber ||
        sample?.phoneNumber ||
        "—",
      department:
        fromState?.department ||
        provisioned?.department ||
        sample?.department ||
        "General",
      designation:
        fromState?.designation ||
        provisioned?.designation ||
        sample?.designation ||
        "Employee",
      workLocation: sample?.workLocation || "Bengaluru HQ",
      shiftTiming: sample?.shiftTiming || "09:00 AM – 06:00 PM",
      joinedDate: provisioned?.createdAt
        ? new Date(provisioned.createdAt).toLocaleDateString([], {
            month: "short",
            year: "numeric",
          })
        : sample?.joinedDate || "Active",
      bio:
        sample?.bio ||
        "Employee profile inspected from the HR Attendance Management Workspace.",
      avatarUrl: "",
    };
  }

  const stored = readStoredEmployee();
  const prefs = readLocalProfilePrefs(stored);
  return {
    ...stored,
    phoneNumber:
      prefs.phoneNumber || (stored.phoneNumber && stored.phoneNumber !== "—" ? stored.phoneNumber : "—"),
    workLocation: stored.workLocation || "Bengaluru HQ",
    shiftTiming: stored.shiftTiming || "09:00 AM – 06:00 PM",
    joinedDate: stored.joinedDate || "Active",
    bio: prefs.bio || stored.bio || "",
    avatarUrl: prefs.avatarUrl || stored.avatarUrl || "",
  };
}

export default function EmployeeProfile({ viewMode = "employee" }) {
  const { employeeId: routeEmployeeId } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const isHrView = viewMode === "hr";
  const fileInputRef = useRef(null);

  const initialProfile = useMemo(
    () =>
      resolveEmployeeProfile({
        viewMode,
        routeEmployeeId,
        locationState: location.state,
      }),
    [viewMode, routeEmployeeId, location.state]
  );

  const [profile, setProfile] = useState(initialProfile);
  const [draft, setDraft] = useState(initialProfile);
  const [isEditing, setIsEditing] = useState(false);
  const [errors, setErrors] = useState({});
  const [photoError, setPhotoError] = useState("");
  const [loadError, setLoadError] = useState("");
  const [loadingProfile, setLoadingProfile] = useState(false);
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [confirmingStatusAction, setConfirmingStatusAction] = useState(false);
  const [statusMessage, setStatusMessage] = useState("");
  const [isDraggingPhoto, setIsDraggingPhoto] = useState(false);
  const [todayAttendance, setTodayAttendance] = useState(() =>
    isHrView ? null : readTodayAttendance(initialProfile)
  );
  const [attendanceRecords, setAttendanceRecords] = useState(() =>
    isHrView ? [] : readEmployeeAttendanceHistory(initialProfile)
  );
  const [attendanceRange, setAttendanceRange] = useState({});

  useEffect(() => {
    setProfile(initialProfile);
    setDraft(initialProfile);
    setIsEditing(false);
    setErrors({});
    setConfirmingStatusAction(false);
    setStatusMessage("");
    setLoadError("");
    setAttendanceRange({});
    setAttendanceRecords(isHrView ? [] : readEmployeeAttendanceHistory(initialProfile));
  }, [initialProfile, isHrView]);

  useEffect(() => {
    if (isHrView) {
      return undefined;
    }
    const syncLocalAttendance = () => {
      setTodayAttendance(readTodayAttendance(profile));
      setAttendanceRecords(readEmployeeAttendanceHistory(profile));
    };
    syncLocalAttendance();
    window.addEventListener("eams:attendance-updated", syncLocalAttendance);
    window.addEventListener("storage", syncLocalAttendance);
    return () => {
      window.removeEventListener("eams:attendance-updated", syncLocalAttendance);
      window.removeEventListener("storage", syncLocalAttendance);
    };
  }, [isHrView, profile]);

  useEffect(() => {
    const token = localStorage.getItem("eams_access_token");
    if (!token) {
      if (isHrView) {
        setLoadError(
          "HR sign-in required: Log in with an HR account at /hr/login to load live status and deactivate or reactivate accounts."
        );
      }
      return undefined;
    }

    let cancelled = false;
    setLoadingProfile(true);
    setLoadError("");

    if (isHrView) {
      const targetId = routeEmployeeId ? decodeURIComponent(routeEmployeeId) : "";
      if (!targetId) {
        setLoadingProfile(false);
        return undefined;
      }

      Promise.allSettled([
        fetchHrEmployeeById(targetId),
        fetchHrEmployeeAttendance(targetId),
      ])
        .then(([empResult, attResult]) => {
          if (cancelled) return;

          if (empResult.status === "fulfilled" && empResult.value) {
            const serverEmp = empResult.value;
            const merged = {
              ...initialProfile,
              ...serverEmp,
              phoneNumber: serverEmp.phoneNumber || initialProfile.phoneNumber || "—",
              department: serverEmp.department || initialProfile.department || "General",
              designation: serverEmp.role === "HR" ? "HR Administrator" : initialProfile.designation,
            };
            setProfile(merged);
            setDraft(merged);
          } else if (empResult.status === "rejected") {
            const status = empResult.reason?.response?.status;
            if (status === 401 || status === 403) {
              setLoadError(
                "HR authorization required: sign in with an HR account at /hr/login to inspect live employee profiles."
              );
            } else {
              setLoadError(extractApiErrorMessage(empResult.reason, "Unable to load employee details."));
            }
          }

          if (attResult.status === "fulfilled" && attResult.value) {
            const attPayload = attResult.value;
            const grouped = groupPunchesByDate(attPayload.records || []);
            setAttendanceRecords(grouped);
            setAttendanceRange({
              fromDate: attPayload.fromDate,
              toDate: attPayload.toDate,
            });
            const todayIso = getTodayIsoDate();
            setTodayAttendance(grouped.find((item) => item.date === todayIso) || null);
          } else if (attResult.status === "rejected" && empResult.status === "fulfilled") {
            setLoadError(
              extractApiErrorMessage(attResult.reason, "Unable to load employee attendance history.")
            );
          }
        })
        .finally(() => {
          if (!cancelled) setLoadingProfile(false);
        });

      return () => {
        cancelled = true;
      };
    }

    loadEmployeeWorkspace({
      onEmployee: (serverEmp) => {
        if (cancelled) return;
        const prefs = readLocalProfilePrefs(serverEmp);
        const merged = {
          ...initialProfile,
          ...serverEmp,
          phoneNumber:
            prefs.phoneNumber ||
            serverEmp.phoneNumber ||
            initialProfile.phoneNumber,
          bio: prefs.bio || initialProfile.bio || "",
          avatarUrl: prefs.avatarUrl || initialProfile.avatarUrl || "",
        };
        setProfile(merged);
        setDraft(merged);
        localStorage.setItem("eams_user", JSON.stringify(merged));
      },
      onAttendanceSynced: ({ todayEntry, historyRows }) => {
        if (cancelled) return;
        setTodayAttendance(todayEntry);
        setAttendanceRecords(historyRows || []);
      },
      onError: (msg) => {
        if (!cancelled) setLoadError(msg);
      },
    }).finally(() => {
      if (!cancelled) setLoadingProfile(false);
    });

    return () => {
      cancelled = true;
    };
  }, [isHrView, routeEmployeeId, initialProfile]);

  const activeData = isEditing ? draft : profile;
  const currentSessionUser = useMemo(() => readStoredEmployee(), []);
  const isViewingOwnHrAccount =
    isHrView &&
    Boolean(currentSessionUser?.employeeId) &&
    String(currentSessionUser.employeeId).toLowerCase() ===
      String(profile.employeeId || "").toLowerCase();
  const isAccountActive = profile.enabled !== false;

  const handleToggleEmployeeStatus = async () => {
    if (!isHrView || updatingStatus || isViewingOwnHrAccount) return;
    const targetId = String(profile.employeeId || "").trim();
    if (!targetId) return;

    if (!localStorage.getItem("eams_access_token")) {
      setConfirmingStatusAction(false);
      setLoadError(
        "HR sign-in required: Log in with an HR account at /hr/login to deactivate or reactivate employee accounts."
      );
      return;
    }

    const nextActive = !isAccountActive;
    setUpdatingStatus(true);
    setLoadError("");
    setStatusMessage("");

    try {
      await updateEmployeeActiveStatus(targetId, nextActive);
      let updatedEnabled = nextActive;
      try {
        const refreshed = await fetchHrEmployeeById(targetId);
        if (refreshed && typeof refreshed.enabled === "boolean") {
          updatedEnabled = refreshed.enabled;
        }
      } catch {
        // Keep optimistic backend-confirmed state if read refresh fails
      }

      const nextProfile = { ...profile, enabled: updatedEnabled };
      setProfile(nextProfile);
      setDraft(nextProfile);
      setConfirmingStatusAction(false);
      window.dispatchEvent(new Event("eams:attendance-updated"));
      setStatusMessage(
        updatedEnabled
          ? `${profile.employeeName} (${targetId}) has been reactivated and can now log in.`
          : `${profile.employeeName} (${targetId}) has been deactivated. Login credentials and portal access are now blocked.`
      );
    } catch (err) {
      const status = err?.response?.status;
      if (status === 401) {
        setLoadError(
          "Session expired or unauthorized (401): Please log in with an HR account at /hr/login and try again."
        );
      } else if (status === 403) {
        setLoadError(
          "HR role required (403): Your current login does not have HR permission to change employee status."
        );
      } else {
        setLoadError(
          extractApiErrorMessage(
            err,
            `Unable to ${nextActive ? "reactivate" : "deactivate"} employee account.`
          )
        );
      }
      setConfirmingStatusAction(false);
    } finally {
      setUpdatingStatus(false);
    }
  };
  const shiftStatusMeta = useMemo(
    () => getShiftStatusMeta(todayAttendance),
    [todayAttendance]
  );
  const attendanceDonuts = useMemo(
    () => computeAttendanceDonutCharts(attendanceRecords, attendanceRange),
    [attendanceRecords, attendanceRange]
  );

  const persistProfileLocally = (nextProfile) => {
    if (isHrView) return;
    try {
      writeLocalProfilePrefs(nextProfile, {
        phoneNumber: nextProfile.phoneNumber,
        bio: nextProfile.bio,
        avatarUrl: nextProfile.avatarUrl,
      });
      localStorage.setItem("eams_user", JSON.stringify(nextProfile));
      window.dispatchEvent(new Event("eams:attendance-updated"));
    } catch {
      // Ignore storage quota issues.
    }
  };

  const processAvatarFile = (file) => {
    if (!file || isHrView) return;
    setPhotoError("");
    setStatusMessage("");

    if (!ALLOWED_IMAGE_TYPES.includes(file.type)) {
      setPhotoError("Please choose a JPG, PNG, or WEBP image.");
      return;
    }

    if (file.size > MAX_AVATAR_BYTES) {
      setPhotoError("Profile photo must be smaller than 2 MB.");
      return;
    }

    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = typeof reader.result === "string" ? reader.result : "";
      const next = { ...profile, avatarUrl: dataUrl };
      setProfile(next);
      setDraft((prev) => ({ ...prev, avatarUrl: dataUrl }));
      persistProfileLocally(next);
      setStatusMessage("Profile photo updated.");
    };
    reader.readAsDataURL(file);
  };

  const handleFieldChange = (event) => {
    const { name, value } = event.target;
    if (!EMPLOYEE_EDITABLE_FIELDS.has(name) || HR_LOCKED_FIELDS.has(name)) {
      return;
    }
    setDraft((prev) => ({ ...prev, [name]: value }));
    if (VALIDATORS[name]) {
      setErrors((prev) => ({ ...prev, [name]: VALIDATORS[name](value) }));
    }
  };

  const handleSave = (event) => {
    event.preventDefault();
    const nextErrors = {};
    for (const [key, validator] of Object.entries(VALIDATORS)) {
      const msg = validator(draft[key]);
      if (msg) nextErrors[key] = msg;
    }
    setErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    const cleaned = {
      ...profile,
      employeeId: profile.employeeId,
      email: profile.email,
      employeeName: profile.employeeName,
      department: profile.department,
      designation: profile.designation,
      workLocation: profile.workLocation,
      shiftTiming: profile.shiftTiming,
      phoneNumber: String(draft.phoneNumber || "").trim(),
      bio: String(draft.bio || "").trim(),
    };

    setProfile(cleaned);
    setDraft(cleaned);
    setIsEditing(false);
    persistProfileLocally(cleaned);
    setStatusMessage(
      "Profile preferences saved in this browser (backend read-only API does not persist phone/bio updates yet). Employee ID & login credentials remain locked."
    );
  };

  const content = (
    <div style={{ display: "flex", flexDirection: "column", gap: 20 }}>
      <style>{`
        .prof-head {
          display: flex;
          flex-wrap: wrap;
          align-items: flex-end;
          justify-content: space-between;
          gap: 14px;
        }
        .prof-card {
          background: #ffffff;
          border: 1px solid #e2ece6;
          border-radius: 16px;
          padding: 22px;
          box-shadow: 0 4px 18px rgba(18, 52, 45, 0.04);
        }
        .prof-grid {
          display: grid;
          grid-template-columns: 1fr 1.45fr;
          gap: 20px;
          align-items: start;
        }
        .prof-btn {
          display: inline-flex;
          align-items: center;
          gap: 7px;
          padding: 9px 15px;
          border-radius: 9px;
          font-size: 13px;
          font-weight: 700;
          cursor: pointer;
          border: 1px solid #d5e2db;
          background: #ffffff;
          color: #183129;
        }
        .prof-btn.primary {
          background: linear-gradient(135deg, #12342d 0%, #059669 100%);
          border-color: #047857;
          color: #ffffff;
        }
        .prof-btn.danger {
          background: #fff1f2;
          border-color: #fecdd3;
          color: #be123c;
        }
        .prof-btn.danger-solid {
          background: #be123c;
          border-color: #9f1239;
          color: #ffffff;
        }
        .prof-btn:disabled {
          opacity: 0.55;
          cursor: not-allowed;
        }
        .prof-fields-grid {
          display: grid;
          grid-template-columns: repeat(2, minmax(0, 1fr));
          gap: 12px;
        }
        .prof-detail-box {
          padding: 12px 14px;
          border-radius: 10px;
          background: #f8fbf9;
          border: 1px solid #e6eeea;
        }
        .prof-detail-box.locked {
          background: #f3f6f4;
          border-color: #dde6e1;
        }
        .prof-detail-box.full {
          grid-column: 1 / -1;
        }
        .prof-lock-pill {
          display: inline-flex;
          align-items: center;
          gap: 4px;
          padding: 2px 7px;
          border-radius: 999px;
          background: #e6eeea;
          color: #466057;
          font-size: 10px;
          font-weight: 700;
        }
        .prof-input {
          width: 100%;
          height: 39px;
          padding: 0 11px;
          border-radius: 8px;
          border: 1px solid #cbd9d1;
          background: #ffffff;
          color: #162e26;
          font-size: 13px;
        }
        .prof-input:focus {
          outline: none;
          border-color: #059669;
          box-shadow: 0 0 0 3px rgba(5, 150, 105, 0.12);
        }
        .prof-input:disabled,
        .prof-input[readonly] {
          background: #eef3f0;
          color: #5b7167;
          border-color: #d6e1db;
          cursor: not-allowed;
        }
        @media (max-width: 980px) {
          .prof-grid {
            grid-template-columns: 1fr;
          }
        }
        @media (max-width: 600px) {
          .prof-fields-grid {
            grid-template-columns: 1fr;
          }
        }
      `}</style>

      <div className="prof-head">
        <div className="eams-page-title" style={{ marginBottom: 0 }}>
          <div>
            <p className="eams-eyebrow">
              {isHrView ? "HR EMPLOYEE DIRECTORY • PROFILE INSPECTOR" : "EMPLOYEE SELF-SERVICE"}
            </p>
            <h1>{isHrView ? `${activeData.employeeName} — Profile` : "My Employee Profile"}</h1>
            <p>
              {isHrView
                ? "Read-only HR view of employee details, assigned credentials, and attendance overview."
                : "View your attendance summary, shift status, and contact details."}
            </p>
          </div>
        </div>

        <div style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap" }}>
          {isHrView ? (
            <>
              <button
                type="button"
                className="prof-btn"
                onClick={() => navigate(-1)}
              >
                <ArrowLeft size={15} />
                Back
              </button>
              {!confirmingStatusAction ? (
                <button
                  type="button"
                  className={`prof-btn ${isAccountActive ? "danger" : "primary"}`}
                  disabled={updatingStatus || loadingProfile || isViewingOwnHrAccount}
                  title={
                    isViewingOwnHrAccount
                      ? "You cannot deactivate your own active HR account."
                      : undefined
                  }
                  onClick={() => setConfirmingStatusAction(true)}
                >
                  {isAccountActive ? <UserX size={15} /> : <UserCheck size={15} />}
                  {isAccountActive ? "Deactivate Account" : "Reactivate Account"}
                </button>
              ) : (
                <>
                  <button
                    type="button"
                    className={`prof-btn ${isAccountActive ? "danger-solid" : "primary"}`}
                    disabled={updatingStatus}
                    onClick={handleToggleEmployeeStatus}
                  >
                    {isAccountActive ? <UserX size={15} /> : <UserCheck size={15} />}
                    {updatingStatus
                      ? "Updating..."
                      : isAccountActive
                        ? "Confirm Deactivate"
                        : "Confirm Reactivate"}
                  </button>
                  <button
                    type="button"
                    className="prof-btn"
                    disabled={updatingStatus}
                    onClick={() => setConfirmingStatusAction(false)}
                  >
                    Cancel
                  </button>
                </>
              )}
            </>
          ) : (
            !isEditing && (
              <button
                type="button"
                className="prof-btn primary"
                onClick={() => {
                  setDraft(profile);
                  setErrors({});
                  setStatusMessage("");
                  setIsEditing(true);
                }}
              >
                <Edit3 size={15} />
                Edit Profile
              </button>
            )
          )}
        </div>
      </div>

      {statusMessage && (
        <div
          style={{
            padding: "12px 15px",
            borderRadius: 10,
            background: "#ecfdf5",
            border: "1px solid #a7f3d0",
            color: "#065f46",
            fontSize: 13,
            fontWeight: 600,
          }}
        >
          {statusMessage}
        </div>
      )}

      {(photoError || loadError) && (
        <div
          role="alert"
          style={{
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            gap: 12,
            flexWrap: "wrap",
            padding: "12px 15px",
            borderRadius: 10,
            background: "#fef2f2",
            border: "1px solid #fecaca",
            color: "#991b1b",
            fontSize: 13,
            fontWeight: 600,
          }}
        >
          <span>{photoError || loadError}</span>
          {!photoError &&
            isHrView &&
            /unauthorized|access denied|hr sign-in|hr authorization|hr role|session expired/i.test(
              loadError || ""
            ) && (
              <button
                type="button"
                onClick={() => navigate("/hr/login")}
                style={{
                  padding: "6px 12px",
                  borderRadius: 8,
                  border: "1px solid #fca5a5",
                  background: "#ffffff",
                  color: "#991b1b",
                  fontSize: 12,
                  fontWeight: 700,
                  cursor: "pointer",
                  whiteSpace: "nowrap",
                }}
              >
                Go to HR Login →
              </button>
            )}
        </div>
      )}

      {loadingProfile && (
        <div
          style={{
            padding: "10px 14px",
            borderRadius: 10,
            background: "#f5f9f6",
            border: "1px solid #d7e5dd",
            color: "#365749",
            fontSize: 12,
            fontWeight: 600,
          }}
        >
          Syncing live profile &amp; attendance records...
        </div>
      )}

      <div className="prof-grid">
        <div style={{ display: "grid", gap: 20 }}>
          <section className="prof-card">
            <div style={{ display: "flex", alignItems: "center", gap: 14, marginBottom: 18 }}>
              <div
                style={{
                  width: 68,
                  height: 68,
                  borderRadius: 16,
                  overflow: "hidden",
                  background: "linear-gradient(135deg, #12342d 0%, #059669 100%)",
                  color: "#ffffff",
                  display: "grid",
                  placeItems: "center",
                  fontSize: 22,
                  fontWeight: 800,
                  flexShrink: 0,
                }}
              >
                {activeData.avatarUrl ? (
                  <img
                    src={activeData.avatarUrl}
                    alt={activeData.employeeName}
                    style={{ width: "100%", height: "100%", objectFit: "cover" }}
                  />
                ) : (
                  <span>{getInitials(activeData.employeeName)}</span>
                )}
              </div>

              <div style={{ minWidth: 0 }}>
                <div style={{ display: "flex", alignItems: "center", gap: 8, flexWrap: "wrap" }}>
                  <h2 style={{ margin: 0, fontSize: 18, color: "#162e26" }}>
                    {activeData.employeeName}
                  </h2>
                  <span
                    style={{
                      padding: "3px 9px",
                      borderRadius: 999,
                      background: "#ecfdf5",
                      border: "1px solid #a7f3d0",
                      color: "#065f46",
                      fontSize: 11,
                      fontWeight: 700,
                    }}
                  >
                    {activeData.employeeId}
                  </span>
                  {typeof activeData.enabled === "boolean" && (
                    <span
                      style={{
                        padding: "3px 9px",
                        borderRadius: 999,
                        background: activeData.enabled ? "#eff6ff" : "#fff1f2",
                        border: `1px solid ${activeData.enabled ? "#bfdbfe" : "#fecdd3"}`,
                        color: activeData.enabled ? "#1d4ed8" : "#be123c",
                        fontSize: 11,
                        fontWeight: 700,
                      }}
                    >
                      {activeData.enabled ? "Active" : "Disabled"}
                    </span>
                  )}
                </div>
                <p style={{ margin: "4px 0 0", fontSize: 13, color: "#5a6e65" }}>
                  {activeData.designation} • {activeData.department}
                </p>
              </div>
            </div>

            <div style={{ display: "grid", gap: 9, fontSize: 13, color: "#264238" }}>
              <div style={{ display: "flex", alignItems: "center", gap: 9 }}>
                <Mail size={15} color="#059669" />
                <span>{activeData.email}</span>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: 9 }}>
                <Phone size={15} color="#059669" />
                <span>{activeData.phoneNumber}</span>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: 9 }}>
                <Building2 size={15} color="#059669" />
                <span>{activeData.department}</span>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: 9 }}>
                <MapPin size={15} color="#059669" />
                <span>{activeData.workLocation}</span>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: 9 }}>
                <Clock3 size={15} color="#059669" />
                <span>Shift: {activeData.shiftTiming}</span>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: 9 }}>
                <CalendarDays size={15} color="#059669" />
                <span>Onboarded: {activeData.joinedDate}</span>
              </div>
            </div>

            {!isHrView && (
              <div
                onDragOver={(e) => {
                  e.preventDefault();
                  setIsDraggingPhoto(true);
                }}
                onDragLeave={() => setIsDraggingPhoto(false)}
                onDrop={(e) => {
                  e.preventDefault();
                  setIsDraggingPhoto(false);
                  processAvatarFile(e.dataTransfer.files?.[0]);
                }}
                style={{
                  marginTop: 18,
                  padding: 12,
                  borderRadius: 10,
                  border: `1px dashed ${isDraggingPhoto ? "#059669" : "#cbd9d1"}`,
                  background: isDraggingPhoto ? "#ecfdf5" : "#f8fbf9",
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "space-between",
                  gap: 10,
                  flexWrap: "wrap",
                }}
              >
                <span style={{ fontSize: 12, color: "#466057" }}>
                  Photo (JPG, PNG, WEBP up to 2 MB)
                </span>
                <div style={{ display: "flex", gap: 8 }}>
                  <input
                    ref={fileInputRef}
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    style={{ display: "none" }}
                    onChange={(e) => {
                      processAvatarFile(e.target.files?.[0]);
                      e.target.value = "";
                    }}
                  />
                  <button
                    type="button"
                    className="prof-btn"
                    style={{ padding: "6px 10px", fontSize: 12 }}
                    onClick={() => fileInputRef.current?.click()}
                  >
                    <Camera size={13} />
                    Upload
                  </button>
                  {activeData.avatarUrl && (
                    <button
                      type="button"
                      className="prof-btn"
                      style={{ padding: "6px 10px", fontSize: 12, color: "#dc2626" }}
                      onClick={() => {
                        const next = { ...profile, avatarUrl: "" };
                        setProfile(next);
                        setDraft((prev) => ({ ...prev, avatarUrl: "" }));
                        persistProfileLocally(next);
                      }}
                    >
                      <Trash2 size={13} />
                    </button>
                  )}
                </div>
              </div>
            )}
          </section>

          <section className="prof-card">
            <div
              style={{
                display: "flex",
                alignItems: "center",
                justifyContent: "space-between",
                gap: 8,
                marginBottom: 14,
                flexWrap: "wrap",
              }}
            >
              <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
                <ShieldCheck size={16} color="#059669" />
                <h2 style={{ margin: 0, fontSize: 15, color: "#162e26" }}>
                  Attendance Summary
                </h2>
              </div>
              {!isHrView && (
                <span
                  style={{
                    padding: "3px 9px",
                    borderRadius: 999,
                    background: shiftStatusMeta.bg,
                    color: shiftStatusMeta.color,
                    border: `1px solid ${shiftStatusMeta.border}`,
                    fontSize: 11,
                    fontWeight: 700,
                  }}
                >
                  {shiftStatusMeta.label}
                </span>
              )}
            </div>

            <div style={{ display: "grid", gap: 12 }}>
              {attendanceDonuts.map((chart) => (
                <DoughnutMetric key={chart.title} {...chart} />
              ))}
            </div>
          </section>
        </div>

        <section className="prof-card">
          <div
            style={{
              display: "flex",
              justifyContent: "space-between",
              alignItems: "center",
              paddingBottom: 12,
              marginBottom: 16,
              borderBottom: "1px solid #ebf2ee",
              flexWrap: "wrap",
              gap: 8,
            }}
          >
            <h2 style={{ margin: 0, fontSize: 16, color: "#162e26" }}>
              Personal &amp; Employment Information
            </h2>
            <span className="prof-lock-pill">
              <Lock size={11} />
              {isHrView ? "HR Directory Record" : "ID & Credentials Locked"}
            </span>
          </div>

          {!isHrView && isEditing ? (
            <form onSubmit={handleSave} noValidate>
              <div
                style={{
                  marginBottom: 14,
                  padding: "10px 12px",
                  borderRadius: 9,
                  background: "#f4f8f5",
                  border: "1px solid #dbe7df",
                  fontSize: 12,
                  color: "#365749",
                }}
              >
                Employee access is limited: <strong>Employee ID</strong>,{" "}
                <strong>Login Email ID</strong>, <strong>Password</strong>,{" "}
                <strong>Department</strong>, and <strong>Shift Timing</strong> are HR-managed and
                cannot be modified.
              </div>

              <div className="prof-fields-grid">
                {EDIT_FIELDS.map((field) => {
                  const isLocked = field.locked;
                  return (
                    <div key={field.name} style={{ display: "grid", gap: 5 }}>
                      <div
                        style={{
                          display: "flex",
                          alignItems: "center",
                          justifyContent: "space-between",
                          gap: 6,
                        }}
                      >
                        <label
                          htmlFor={`prof-${field.name}`}
                          style={{ fontSize: 12, fontWeight: 700, color: "#264238" }}
                        >
                          {field.label}
                          {!isLocked && field.required && (
                            <span style={{ color: "#dc2626" }}> *</span>
                          )}
                        </label>
                        {isLocked && (
                          <span className="prof-lock-pill">
                            <Lock size={10} /> Locked
                          </span>
                        )}
                      </div>
                      <input
                        id={`prof-${field.name}`}
                        name={field.name}
                        type={field.type}
                        value={(isLocked ? profile[field.name] : draft[field.name]) || ""}
                        onChange={handleFieldChange}
                        readOnly={isLocked}
                        disabled={isLocked}
                        inputMode={field.inputMode}
                        maxLength={field.maxLength}
                        className="prof-input"
                      />
                      {!isLocked && errors[field.name] && (
                        <span style={{ fontSize: 11, color: "#dc2626", fontWeight: 600 }}>
                          {errors[field.name]}
                        </span>
                      )}
                    </div>
                  );
                })}

                <div style={{ gridColumn: "1 / -1", display: "grid", gap: 5 }}>
                  <label
                    htmlFor="prof-bio"
                    style={{ fontSize: 12, fontWeight: 700, color: "#264238" }}
                  >
                    Professional Summary
                  </label>
                  <textarea
                    id="prof-bio"
                    name="bio"
                    rows={3}
                    value={draft.bio || ""}
                    onChange={handleFieldChange}
                    maxLength={300}
                    style={{
                      width: "100%",
                      padding: 11,
                      borderRadius: 8,
                      border: "1px solid #cbd9d1",
                      font: "inherit",
                      fontSize: 13,
                    }}
                  />
                </div>
              </div>

              <div
                style={{
                  display: "flex",
                  justifyContent: "flex-end",
                  gap: 10,
                  marginTop: 18,
                  paddingTop: 14,
                  borderTop: "1px solid #ebf2ee",
                }}
              >
                <button
                  type="button"
                  className="prof-btn"
                  onClick={() => {
                    setDraft(profile);
                    setErrors({});
                    setIsEditing(false);
                  }}
                >
                  Cancel
                </button>
                <button type="submit" className="prof-btn primary">
                  <Check size={15} />
                  Save Changes
                </button>
              </div>
            </form>
          ) : (
            <div className="prof-fields-grid">
              {EDIT_FIELDS.map((field) => (
                <div
                  key={field.name}
                  className={`prof-detail-box ${
                    !isHrView && field.locked ? "locked" : ""
                  }`}
                >
                  <div
                    style={{
                      display: "flex",
                      alignItems: "center",
                      justifyContent: "space-between",
                      gap: 6,
                      fontSize: 11,
                      fontWeight: 700,
                      textTransform: "uppercase",
                      letterSpacing: "0.04em",
                      color: "#6b7f76",
                    }}
                  >
                    <span>{field.label}</span>
                    {!isHrView && field.locked && <Lock size={11} color="#6b7f76" />}
                  </div>
                  <div
                    style={{
                      marginTop: 5,
                      fontSize: 13,
                      fontWeight: 700,
                      color: "#162e26",
                      wordBreak: "break-word",
                    }}
                  >
                    {profile[field.name] || "—"}
                  </div>
                </div>
              ))}
              <div className="prof-detail-box full locked">
                <div
                  style={{
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "space-between",
                    gap: 6,
                    fontSize: 11,
                    fontWeight: 700,
                    textTransform: "uppercase",
                    letterSpacing: "0.04em",
                    color: "#6b7f76",
                  }}
                >
                  <span>Portal Login Password</span>
                  <span className="prof-lock-pill">
                    <Lock size={10} /> HR Only
                  </span>
                </div>
                <div style={{ marginTop: 5, fontSize: 13, fontWeight: 700, color: "#162e26" }}>
                  •••••••••••• (Cannot be changed by employee)
                </div>
              </div>
              <div className="prof-detail-box full">
                <div
                  style={{
                    fontSize: 11,
                    fontWeight: 700,
                    textTransform: "uppercase",
                    letterSpacing: "0.04em",
                    color: "#6b7f76",
                  }}
                >
                  Professional Summary
                </div>
                <div style={{ marginTop: 6, fontSize: 13, color: "#365749", lineHeight: 1.55 }}>
                  {profile.bio || "No summary provided yet."}
                </div>
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );

  if (isHrView) {
    return <HRWorkspaceShell role="HR">{content}</HRWorkspaceShell>;
  }

  return (
    <EmployeeShell employee={profile} subtitle="Employee Profile & Role Overview">
      {content}
    </EmployeeShell>
  );
}
