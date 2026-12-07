import { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  CalendarDays,
  CalendarRange,
  CheckCircle2,
  Clock3,
  Download,
  RefreshCw,
  Search,
  UserCheck,
  UserX,
  XCircle,
} from "lucide-react";
import api from "../../services/api";
import {
  format12HourTime,
  getLocalIsoDate,
  getMergedDailyAttendance,
  getMergedMonthlyAttendance,
  listKnownEmployees,
} from "../../services/attendanceLedger";
import HRWorkspaceShell from "./HRWorkspaceShell";

const MONTH_OPTIONS = [
  { value: 1, label: "January" },
  { value: 2, label: "February" },
  { value: 3, label: "March" },
  { value: 4, label: "April" },
  { value: 5, label: "May" },
  { value: 6, label: "June" },
  { value: 7, label: "July" },
  { value: 8, label: "August" },
  { value: 9, label: "September" },
  { value: 10, label: "October" },
  { value: 11, label: "November" },
  { value: 12, label: "December" },
];

const DEFAULT_OFFICE_START = "09:00";
const DEFAULT_OFFICE_END = "18:00";

function parseTimeToMinutes(timeValue) {
  if (!timeValue) return null;
  const parts = String(timeValue).trim().split(":");
  if (parts.length < 2) return null;
  const hours = Number(parts[0]);
  const minutes = Number(parts[1]);
  if (!Number.isFinite(hours) || !Number.isFinite(minutes)) return null;
  return hours * 60 + minutes;
}

function formatDeltaDuration(absMinutes) {
  const hours = Math.floor(absMinutes / 60);
  const mins = absMinutes % 60;
  const hrPart = hours === 1 ? "1 hr" : `${hours} hrs`;
  const minPart = mins === 1 ? "1 min" : `${mins} mins`;
  if (hours > 0 && mins > 0) return `${hrPart} ${minPart}`;
  if (hours > 0) return hrPart;
  return minPart;
}

function evaluateShiftTiming(timeValue, targetMinutes, type) {
  const actualMinutes = parseTimeToMinutes(timeValue);
  if (actualMinutes === null || targetMinutes === null) {
    return {
      label: type === "in" ? "No login" : "No logout",
      tone: "neutral",
      diffMinutes: 0,
      kind: "none",
    };
  }

  const diff = actualMinutes - targetMinutes;
  if (diff === 0) {
    return { label: "On time", tone: "ontime", diffMinutes: 0, kind: "ontime" };
  }

  const duration = formatDeltaDuration(Math.abs(diff));
  if (diff > 0) {
    return {
      label: `${duration} late`,
      tone: type === "in" ? "warn" : "info",
      diffMinutes: diff,
      kind: "late",
    };
  }

  return {
    label: `${duration} early`,
    tone: type === "in" ? "info" : "warn",
    diffMinutes: Math.abs(diff),
    kind: "early",
  };
}

function formatHoursParts(hoursValue) {
  const num = Number(hoursValue) || 0;
  const totalMinutes = Math.round(num * 60);
  const wholeHours = Math.floor(totalMinutes / 60);
  const mins = totalMinutes % 60;
  return {
    decimal: `${num.toFixed(2)} hrs`,
    duration: `${wholeHours}h ${String(mins).padStart(2, "0")}m`,
  };
}

function formatHours(hoursValue) {
  const parts = formatHoursParts(hoursValue);
  return `${parts.decimal} (${parts.duration})`;
}

function getInitials(name, employeeId) {
  const cleaned = String(name || "").trim();
  if (!cleaned) return `E${employeeId}`;
  return cleaned
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || "")
    .join("");
}

function getAuthHeaders() {
  const token =
    localStorage.getItem("eams_access_token") || localStorage.getItem("eams_token");
  return token ? { Authorization: `Bearer ${token}` } : {};
}

function summarizeRecords(records, startMinutes = 540, endMinutes = 1080) {
  let presentDays = 0;
  let absentDays = 0;
  let totalWorkingHours = 0;
  let lateLogins = 0;
  let totalLateLoginMinutes = 0;
  let earlyLogins = 0;
  let earlyLogouts = 0;
  let totalEarlyLogoutMinutes = 0;
  let lateLogouts = 0;

  for (const row of records) {
    const status = String(row.status || "").toUpperCase();
    if (status === "PRESENT") presentDays += 1;
    else if (status === "ABSENT") absentDays += 1;
    totalWorkingHours += Number(row.workingHours) || 0;

    const inEval = evaluateShiftTiming(row.checkIn, startMinutes, "in");
    if (inEval.kind === "late") {
      lateLogins += 1;
      totalLateLoginMinutes += inEval.diffMinutes;
    } else if (inEval.kind === "early") {
      earlyLogins += 1;
    }

    const outEval = evaluateShiftTiming(row.checkOut, endMinutes, "out");
    if (outEval.kind === "early") {
      earlyLogouts += 1;
      totalEarlyLogoutMinutes += outEval.diffMinutes;
    } else if (outEval.kind === "late") {
      lateLogouts += 1;
    }
  }

  return {
    presentDays,
    absentDays,
    totalWorkingHours: Math.round(totalWorkingHours * 100) / 100,
    lateLogins,
    totalLateLoginMinutes,
    earlyLogins,
    earlyLogouts,
    totalEarlyLogoutMinutes,
    lateLogouts,
  };
}

function exportRowsToCsv(rows, filename, startMinutes, endMinutes) {
  const headers = [
    "Employee ID",
    "Employee Name",
    "Department",
    "Date",
    "Check In",
    "Login Timing",
    "Check Out",
    "Logout Timing",
    "Status",
    "Working Hours",
  ];
  const lines = [
    headers.join(","),
    ...rows.map((r) => {
      const inTiming = evaluateShiftTiming(r.checkIn, startMinutes, "in").label;
      const outTiming = evaluateShiftTiming(r.checkOut, endMinutes, "out").label;
      return [
        r.employeeId,
        r.employeeName || `Employee #${r.employeeId}`,
        r.department || "—",
        r.attendanceDate,
        format12HourTime(r.checkIn),
        inTiming,
        format12HourTime(r.checkOut),
        outTiming,
        r.status,
        Number(r.workingHours || 0).toFixed(2),
      ]
        .map((v) => `"${String(v ?? "").replace(/"/g, '""')}"`)
        .join(",");
    }),
  ];

  const blob = new Blob([lines.join("\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

export default function AttendanceReports() {
  const navigate = useNavigate();
  const initialDate = useMemo(() => getLocalIsoDate(), []);
  const initialNow = useMemo(() => new Date(), []);

  const [activeTab, setActiveTab] = useState("daily");
  const [officeStart, setOfficeStart] = useState(DEFAULT_OFFICE_START);
  const [officeEnd, setOfficeEnd] = useState(DEFAULT_OFFICE_END);
  const [searchDate, setSearchDate] = useState(initialDate);
  const [dailyEmployeeId, setDailyEmployeeId] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");

  const startMinutes = useMemo(() => parseTimeToMinutes(officeStart) ?? 540, [officeStart]);
  const endMinutes = useMemo(() => parseTimeToMinutes(officeEnd) ?? 1080, [officeEnd]);

  const [monthlyEmployeeId, setMonthlyEmployeeId] = useState("ALL");
  const [selectedYear, setSelectedYear] = useState(initialNow.getFullYear());
  const [selectedMonth, setSelectedMonth] = useState(initialNow.getMonth() + 1);

  const [backendDailyRows, setBackendDailyRows] = useState([]);
  const [backendMonthlyRows, setBackendMonthlyRows] = useState([]);
  const [knownEmployees, setKnownEmployees] = useState(() => listKnownEmployees());

  const [dailyRows, setDailyRows] = useState(() =>
    getMergedDailyAttendance({ date: initialDate })
  );
  const [monthlySummary, setMonthlySummary] = useState(() => {
    const initial = getMergedMonthlyAttendance({
      employeeQuery: "ALL",
      year: initialNow.getFullYear(),
      month: initialNow.getMonth() + 1,
    });
    const stats = summarizeRecords(initial);
    return {
      employeeId: "ALL",
      year: initialNow.getFullYear(),
      month: initialNow.getMonth() + 1,
      ...stats,
      records: initial,
    };
  });

  const [dataSource, setDataSource] = useState(() =>
    dailyRows.some((r) => r.source === "PORTAL") ? "PORTAL" : "SAMPLE"
  );
  const [loading, setLoading] = useState(false);
  const [notice, setNotice] = useState("");

  const refreshMergedReports = useCallback(() => {
    setKnownEmployees(listKnownEmployees());

    const nextDaily = getMergedDailyAttendance({
      backendRows: backendDailyRows,
      date: searchDate,
      query: dailyEmployeeId,
    });
    setDailyRows(nextDaily);

    const nextMonthly = getMergedMonthlyAttendance({
      backendRows: backendMonthlyRows,
      employeeQuery: monthlyEmployeeId,
      year: Number(selectedYear),
      month: Number(selectedMonth),
    });
    const mStats = summarizeRecords(nextMonthly, startMinutes, endMinutes);
    setMonthlySummary({
      employeeId: monthlyEmployeeId.trim() || "ALL",
      year: Number(selectedYear),
      month: Number(selectedMonth),
      ...mStats,
      records: nextMonthly,
    });

    const hasDb = backendDailyRows.length > 0 || backendMonthlyRows.length > 0;
    const hasPortal =
      nextDaily.some((r) => r.source === "PORTAL") ||
      nextMonthly.some((r) => r.source === "PORTAL");
    setDataSource(hasDb ? "LIVE" : hasPortal ? "PORTAL" : "SAMPLE");
  }, [
    backendDailyRows,
    backendMonthlyRows,
    searchDate,
    dailyEmployeeId,
    monthlyEmployeeId,
    selectedYear,
    selectedMonth,
    startMinutes,
    endMinutes,
  ]);

  useEffect(() => {
    refreshMergedReports();
  }, [refreshMergedReports]);

  useEffect(() => {
    const handleSync = () => refreshMergedReports();
    window.addEventListener("eams:attendance-updated", handleSync);
    window.addEventListener("storage", handleSync);
    window.addEventListener("focus", handleSync);
    return () => {
      window.removeEventListener("eams:attendance-updated", handleSync);
      window.removeEventListener("storage", handleSync);
      window.removeEventListener("focus", handleSync);
    };
  }, [refreshMergedReports]);

  const visibleDailyRows = useMemo(() => {
    if (statusFilter === "ALL") return dailyRows;
    return dailyRows.filter((row) => String(row.status).toUpperCase() === statusFilter);
  }, [dailyRows, statusFilter]);

  const dailySummary = useMemo(
    () => summarizeRecords(visibleDailyRows, startMinutes, endMinutes),
    [visibleDailyRows, startMinutes, endMinutes]
  );

  const visibleMonthlyRows = useMemo(() => {
    const rows = monthlySummary.records || [];
    if (statusFilter === "ALL") return rows;
    return rows.filter((row) => String(row.status).toUpperCase() === statusFilter);
  }, [monthlySummary.records, statusFilter]);

  const monthlyPunctuality = useMemo(
    () => summarizeRecords(visibleMonthlyRows, startMinutes, endMinutes),
    [visibleMonthlyRows, startMinutes, endMinutes]
  );

  const handleDailySearch = async (event) => {
    if (event) event.preventDefault();
    setLoading(true);
    setNotice("");

    const trimmedQuery = dailyEmployeeId.trim();
    const numericId = /^\d+$/.test(trimmedQuery) ? Number(trimmedQuery) : null;

    let fetchedDbRows = [];
    try {
      if (searchDate && (trimmedQuery === "" || numericId !== null)) {
        const params = { date: searchDate };
        if (numericId !== null) params.employeeId = numericId;

        const { data } = await api.get("/api/attendance/search", {
          params,
          headers: getAuthHeaders(),
        });
        fetchedDbRows = Array.isArray(data) ? data : [];
      }
    } catch {
      fetchedDbRows = [];
    } finally {
      setBackendDailyRows(fetchedDbRows);
      const merged = getMergedDailyAttendance({
        backendRows: fetchedDbRows,
        date: searchDate,
        query: trimmedQuery,
      });
      setDailyRows(merged);
      setLoading(false);

      if (merged.length === 0) {
        setNotice(
          `No attendance records matched${searchDate ? ` on ${searchDate}` : ""}${
            trimmedQuery ? ` for "${trimmedQuery}"` : ""
          }.`
        );
      }
    }
  };

  const handleResetDaily = () => {
    setSearchDate("");
    setDailyEmployeeId("");
    setStatusFilter("ALL");
    setBackendDailyRows([]);
    const mergedAll = getMergedDailyAttendance({});
    setDailyRows(mergedAll);
    setNotice("Showing attendance across all recorded dates and employees.");
  };

  const handleMonthlySearch = async (event) => {
    if (event) event.preventDefault();
    setLoading(true);
    setNotice("");

    const trimmedQuery = monthlyEmployeeId.trim() || "ALL";
    const numericId = /^\d+$/.test(trimmedQuery) ? Number(trimmedQuery) : null;

    let fetchedMonthly = [];
    try {
      if (numericId !== null) {
        const { data } = await api.get("/api/attendance/monthly", {
          params: {
            employeeId: numericId,
            year: Number(selectedYear),
            month: Number(selectedMonth),
          },
          headers: getAuthHeaders(),
        });
        fetchedMonthly = Array.isArray(data?.records) ? data.records : [];
      }
    } catch {
      fetchedMonthly = [];
    } finally {
      setBackendMonthlyRows(fetchedMonthly);
      const merged = getMergedMonthlyAttendance({
        backendRows: fetchedMonthly,
        employeeQuery: trimmedQuery,
        year: Number(selectedYear),
        month: Number(selectedMonth),
      });
      const stats = summarizeRecords(merged, startMinutes, endMinutes);
      setMonthlySummary({
        employeeId: trimmedQuery,
        year: Number(selectedYear),
        month: Number(selectedMonth),
        ...stats,
        records: merged,
      });
      setLoading(false);

      if (merged.length === 0) {
        setNotice(
          `No attendance entries found for ${trimmedQuery} in ${selectedYear}-${String(
            selectedMonth
          ).padStart(2, "0")}.`
        );
      }
    }
  };

  const activeStats = activeTab === "daily" ? dailySummary : monthlySummary;
  const activePunctuality = activeTab === "daily" ? dailySummary : monthlyPunctuality;
  const totalTrackedDays = (activeStats.presentDays || 0) + (activeStats.absentDays || 0);
  const attendanceRate =
    totalTrackedDays > 0
      ? Math.round(((activeStats.presentDays || 0) / totalTrackedDays) * 1000) / 10
      : 0;
  const exportRows = activeTab === "daily" ? visibleDailyRows : visibleMonthlyRows;

  return (
    <HRWorkspaceShell>
      <style>{`
        .hr-reports {
          display: flex;
          flex-direction: column;
          gap: 20px;
        }
        .hr-rep-head {
          display: flex;
          flex-wrap: wrap;
          align-items: flex-end;
          justify-content: space-between;
          gap: 16px;
        }
        .hr-rep-head-controls {
          display: flex;
          align-items: center;
          gap: 12px;
          flex-wrap: wrap;
        }
        .hr-rep-tabs {
          display: inline-flex;
          background: #eaf1ed;
          padding: 4px;
          border-radius: 10px;
          border: 1px solid #d7e3dc;
          gap: 4px;
        }
        .hr-rep-tab {
          display: inline-flex;
          align-items: center;
          gap: 7px;
          height: 34px;
          padding: 0 14px;
          border: 0;
          border-radius: 7px;
          background: transparent;
          color: #446055;
          font-size: 12px;
          font-weight: 700;
          cursor: pointer;
          transition: background-color 0.15s ease, color 0.15s ease;
        }
        .hr-rep-tab.is-active {
          background: #12342d;
          color: #ffffff;
        }
        .hr-rep-source-badge {
          display: inline-flex;
          align-items: center;
          gap: 6px;
          height: 30px;
          padding: 0 12px;
          border-radius: 999px;
          font-size: 11px;
          font-weight: 700;
          background: #edf5ef;
          color: #205b46;
          border: 1px solid #cfe2d6;
        }
        .hr-rep-source-badge.sample {
          background: #fffbeb;
          color: #92400e;
          border-color: #fde68a;
        }
        .hr-rep-stats {
          display: grid;
          grid-template-columns: repeat(4, minmax(0, 1fr));
          gap: 16px;
        }
        .hr-rep-stat-card {
          background: #ffffff;
          border: 1px solid #e2ece6;
          border-radius: 14px;
          padding: 20px;
          display: flex;
          align-items: center;
          gap: 14px;
          box-shadow: 0 1px 3px rgba(18, 52, 45, 0.04);
        }
        .hr-rep-stat-icon {
          width: 44px;
          height: 44px;
          border-radius: 11px;
          display: grid;
          place-items: center;
          flex-shrink: 0;
        }
        .hr-rep-stat-icon.green {
          background: #ecfdf5;
          color: #15803d;
        }
        .hr-rep-stat-icon.rose {
          background: #fff1f2;
          color: #be123c;
        }
        .hr-rep-stat-icon.teal {
          background: #edf5ef;
          color: #205b46;
        }
        .hr-rep-stat-icon.blue {
          background: #eff6ff;
          color: #1d4ed8;
        }
        .hr-rep-stat-body {
          min-width: 0;
        }
        .hr-rep-stat-body span {
          display: block;
          font-size: 12px;
          font-weight: 600;
          color: #6b7f76;
        }
        .hr-rep-stat-body strong {
          display: block;
          font-family: Manrope, sans-serif;
          font-size: 24px;
          font-weight: 800;
          color: #162e26;
          margin: 3px 0 2px;
          font-variant-numeric: tabular-nums;
          line-height: 1.15;
        }
        .hr-rep-stat-body small {
          display: block;
          font-size: 11px;
          color: #82928a;
        }
        .hr-rep-panel {
          background: #ffffff;
          border: 1px solid #e2ece6;
          border-radius: 14px;
          padding: 24px;
          display: flex;
          flex-direction: column;
          gap: 18px;
          box-shadow: 0 2px 8px rgba(18, 52, 45, 0.04);
        }
        .hr-rep-toolbar {
          display: flex;
          flex-wrap: wrap;
          align-items: flex-end;
          gap: 14px;
          padding-bottom: 18px;
          border-bottom: 1px solid #edf3ef;
        }
        .hr-rep-field {
          display: flex;
          flex-direction: column;
          gap: 6px;
          flex: 1 1 165px;
          max-width: 220px;
        }
        .hr-rep-field label {
          font-size: 11px;
          font-weight: 700;
          text-transform: uppercase;
          letter-spacing: 0.04em;
          color: #5b7167;
        }
        .hr-rep-field input,
        .hr-rep-field select {
          width: 100%;
          height: 40px;
          border: 1px solid #d5e2da;
          border-radius: 8px;
          padding: 0 12px;
          font-size: 13px;
          color: #1e332b;
          background: #ffffff;
          outline: none;
          transition: border-color 0.15s ease, box-shadow 0.15s ease;
        }
        .hr-rep-field input:focus,
        .hr-rep-field select:focus {
          border-color: #205b46;
          box-shadow: 0 0 0 3px rgba(32, 91, 70, 0.12);
        }
        .hr-rep-btn-row {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          gap: 10px;
          margin-left: auto;
        }
        .hr-rep-btn {
          display: inline-flex;
          align-items: center;
          justify-content: center;
          gap: 7px;
          height: 40px;
          padding: 0 16px;
          border-radius: 8px;
          font-size: 12px;
          font-weight: 700;
          border: 1px solid transparent;
          cursor: pointer;
          white-space: nowrap;
          transition: background-color 0.15s ease, border-color 0.15s ease;
        }
        .hr-rep-btn:disabled {
          opacity: 0.55;
          cursor: not-allowed;
        }
        .hr-rep-btn.primary {
          background: #205b46;
          color: #ffffff;
        }
        .hr-rep-btn.primary:hover:not(:disabled) {
          background: #174535;
        }
        .hr-rep-btn.secondary {
          background: #f3f7f4;
          color: #2c4a3e;
          border-color: #d5e2da;
        }
        .hr-rep-btn.secondary:hover:not(:disabled) {
          background: #e6efe9;
        }
        .hr-rep-notice {
          padding: 11px 14px;
          border-radius: 9px;
          background: #f5f9f6;
          border: 1px solid #d7e5dd;
          color: #365749;
          font-size: 12px;
        }
        .hr-rep-progress-wrap {
          display: flex;
          flex-direction: column;
          gap: 8px;
          padding: 14px 16px;
          border-radius: 10px;
          background: #fafdfb;
          border: 1px solid #e8f0eb;
        }
        .hr-rep-progress-bar {
          width: 100%;
          height: 9px;
          border-radius: 999px;
          background: #ffe4e6;
          overflow: hidden;
        }
        .hr-rep-progress-fill {
          height: 100%;
          background: #205b46;
          border-radius: 999px;
          transition: width 0.25s ease;
        }
        .hr-rep-progress-legend {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          justify-content: space-between;
          gap: 12px;
          font-size: 12px;
          color: #53685f;
        }
        .hr-rep-table-wrap {
          overflow-x: auto;
          border: 1px solid #e2ece6;
          border-radius: 11px;
          background: #ffffff;
        }
        .hr-rep-table {
          width: 100%;
          border-collapse: collapse;
          font-size: 13px;
        }
        .hr-rep-table th {
          text-align: left;
          padding: 13px 16px;
          font-size: 11px;
          font-weight: 700;
          text-transform: uppercase;
          letter-spacing: 0.05em;
          color: #637970;
          background: #f5f9f6;
          border-bottom: 1px solid #dde8e1;
          white-space: nowrap;
        }
        .hr-rep-table th.is-center,
        .hr-rep-table td.is-center {
          text-align: center;
        }
        .hr-rep-table td {
          padding: 14px 16px;
          border-bottom: 1px solid #edf3ef;
          color: #1e332b;
          vertical-align: middle;
          white-space: nowrap;
        }
        .hr-rep-table tbody tr:last-child td {
          border-bottom: 0;
        }
        .hr-rep-table tbody tr:hover {
          background: #f8fbf9;
        }
        .hr-rep-id-badge {
          display: inline-flex;
          align-items: center;
          padding: 3px 9px;
          border-radius: 6px;
          background: #f1f6f3;
          border: 1px solid #dde8e1;
          font-size: 12px;
          font-weight: 700;
          color: #205b46;
          font-variant-numeric: tabular-nums;
        }
        .hr-rep-emp-cell {
          display: flex;
          align-items: center;
          gap: 10px;
        }
        .hr-rep-avatar {
          width: 32px;
          height: 32px;
          border-radius: 50%;
          background: #e2f1e6;
          color: #205b46;
          font-size: 11px;
          font-weight: 800;
          display: grid;
          place-items: center;
          flex-shrink: 0;
        }
        .hr-rep-dept {
          color: #556b62;
          font-weight: 500;
        }
        .hr-rep-date {
          font-variant-numeric: tabular-nums;
          color: #2c433a;
          font-weight: 600;
        }
        .hr-rep-status {
          display: inline-flex;
          align-items: center;
          justify-content: center;
          gap: 5px;
          min-width: 92px;
          padding: 5px 12px;
          border-radius: 999px;
          font-size: 11px;
          font-weight: 700;
        }
        .hr-rep-status.present {
          background: #ecfdf5;
          color: #15803d;
          border: 1px solid #bbf7d0;
        }
        .hr-rep-status.absent {
          background: #fff1f2;
          color: #be123c;
          border: 1px solid #fecdd3;
        }
        .hr-rep-shift-bar {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          justify-content: space-between;
          gap: 14px;
          padding: 12px 16px;
          border-radius: 10px;
          background: #f6faf7;
          border: 1px solid #dce9e1;
          font-size: 12px;
          color: #2f4b40;
        }
        .hr-rep-shift-inputs {
          display: inline-flex;
          flex-wrap: wrap;
          align-items: center;
          gap: 12px;
        }
        .hr-rep-shift-inputs label {
          display: inline-flex;
          align-items: center;
          gap: 7px;
          font-weight: 700;
          font-size: 11px;
          color: #466156;
        }
        .hr-rep-shift-inputs input {
          height: 32px;
          border: 1px solid #d0dfd6;
          border-radius: 7px;
          padding: 0 9px;
          font-size: 12px;
          color: #162e26;
          background: #ffffff;
        }
        .hr-rep-punctuality-chips {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          gap: 8px;
        }
        .hr-rep-chip {
          display: inline-flex;
          align-items: center;
          gap: 5px;
          padding: 4px 10px;
          border-radius: 999px;
          font-size: 11px;
          font-weight: 600;
          background: #ffffff;
          border: 1px solid #dce8e1;
          color: #3e594e;
        }
        .hr-rep-chip.warn {
          background: #fffbeb;
          border-color: #fde68a;
          color: #b45309;
        }
        .hr-rep-chip.info {
          background: #eff6ff;
          border-color: #bfdbfe;
          color: #1d4ed8;
        }
        .hr-rep-time-cell {
          display: flex;
          flex-direction: column;
          align-items: flex-start;
          gap: 5px;
        }
        .hr-rep-time-main {
          font-weight: 700;
          color: #162e26;
          font-variant-numeric: tabular-nums;
          line-height: 1.2;
        }
        .hr-rep-hours-sub {
          font-size: 11px;
          font-weight: 600;
          color: #6d8279;
          font-variant-numeric: tabular-nums;
        }
        .hr-rep-timing-pill {
          display: inline-block;
          padding: 2px 8px;
          border-radius: 999px;
          font-size: 10px;
          font-weight: 700;
          white-space: nowrap;
        }
        .hr-rep-timing-pill.ontime {
          background: #ecfdf5;
          color: #15803d;
        }
        .hr-rep-timing-pill.warn {
          background: #fffbeb;
          color: #b45309;
        }
        .hr-rep-timing-pill.info {
          background: #eff6ff;
          color: #1d4ed8;
        }
        .hr-rep-timing-pill.neutral {
          background: #f1f5f9;
          color: #64748b;
        }
        .hr-rep-empty {
          text-align: center;
          padding: 36px 16px;
          color: #70857c;
          font-size: 13px;
        }
        @media (max-width: 1100px) {
          .hr-rep-stats {
            grid-template-columns: repeat(2, minmax(0, 1fr));
          }
          .hr-rep-field {
            max-width: none;
          }
          .hr-rep-btn-row {
            margin-left: 0;
            width: 100%;
          }
        }
        @media (max-width: 600px) {
          .hr-rep-panel {
            padding: 16px;
          }
          .hr-rep-stats {
            grid-template-columns: 1fr;
          }
        }
      `}</style>

      <div className="hr-reports">
        <div className="hr-rep-head">
          <div className="eams-page-title" style={{ marginBottom: 0 }}>
            <div>
              <p className="eams-eyebrow">ATTENDANCE ANALYTICS</p>
              <h1>Attendance Reports</h1>
              <p>Review daily logs, monthly attendance summaries, present/absent counts, and working hours.</p>
            </div>
          </div>

          <div className="hr-rep-head-controls">
            <span className={`hr-rep-source-badge ${dataSource === "SAMPLE" ? "sample" : ""}`}>
              {dataSource === "LIVE"
                ? "Live Database + Sync"
                : dataSource === "PORTAL"
                  ? "Live Employee Sync"
                  : "Sample Preview"}
            </span>
            <div className="hr-rep-tabs" role="tablist" aria-label="Report view mode">
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === "daily"}
                className={`hr-rep-tab ${activeTab === "daily" ? "is-active" : ""}`}
                onClick={() => setActiveTab("daily")}
              >
                <CalendarDays size={15} />
                Daily &amp; Date Search
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === "monthly"}
                className={`hr-rep-tab ${activeTab === "monthly" ? "is-active" : ""}`}
                onClick={() => setActiveTab("monthly")}
              >
                <CalendarRange size={15} />
                Monthly Report
              </button>
            </div>
          </div>
        </div>

        <section className="hr-rep-stats" aria-label="Attendance summary metrics">
          <article className="hr-rep-stat-card">
            <div className="hr-rep-stat-icon green">
              <UserCheck size={20} />
            </div>
            <div className="hr-rep-stat-body">
              <span>Present Days</span>
              <strong>{activeStats.presentDays}</strong>
              <small>
                {activeTab === "daily" ? "Employees / records present" : "Total days marked PRESENT"}
              </small>
            </div>
          </article>

          <article className="hr-rep-stat-card">
            <div className="hr-rep-stat-icon rose">
              <UserX size={20} />
            </div>
            <div className="hr-rep-stat-body">
              <span>Absent Days</span>
              <strong>{activeStats.absentDays}</strong>
              <small>
                {activeTab === "daily" ? "Employees / records absent" : "Total days marked ABSENT"}
              </small>
            </div>
          </article>

          <article className="hr-rep-stat-card">
            <div className="hr-rep-stat-icon teal">
              <Clock3 size={20} />
            </div>
            <div className="hr-rep-stat-body">
              <span>Working Hours</span>
              <strong>{Number(activeStats.totalWorkingHours || 0).toFixed(2)} hrs</strong>
              <small>Total logged duration</small>
            </div>
          </article>

          <article className="hr-rep-stat-card">
            <div className="hr-rep-stat-icon blue">
              <CalendarRange size={20} />
            </div>
            <div className="hr-rep-stat-body">
              <span>Attendance Rate</span>
              <strong>{attendanceRate}%</strong>
              <small>{totalTrackedDays} tracked entries</small>
            </div>
          </article>
        </section>

        <section className="hr-rep-panel">
          {activeTab === "daily" ? (
            <form className="hr-rep-toolbar" onSubmit={handleDailySearch}>
              <div className="hr-rep-field">
                <label htmlFor="rep-search-date">Search by Date</label>
                <input
                  id="rep-search-date"
                  type="date"
                  value={searchDate}
                  onChange={(e) => setSearchDate(e.target.value)}
                />
              </div>

              <div className="hr-rep-field">
                <label htmlFor="rep-daily-emp">Employee ID or Name (Optional)</label>
                <input
                  id="rep-daily-emp"
                  type="text"
                  list="rep-known-employees"
                  placeholder="e.g. EMP-1024, 1, Manoj"
                  value={dailyEmployeeId}
                  onChange={(e) => setDailyEmployeeId(e.target.value)}
                />
              </div>

              <div className="hr-rep-field">
                <label htmlFor="rep-status-filter">Status Filter</label>
                <select
                  id="rep-status-filter"
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value)}
                >
                  <option value="ALL">All Statuses</option>
                  <option value="PRESENT">Present Only</option>
                  <option value="ABSENT">Absent Only</option>
                </select>
              </div>

              <div className="hr-rep-btn-row">
                <button type="submit" className="hr-rep-btn primary" disabled={loading}>
                  <Search size={14} />
                  {loading ? "Searching..." : "Search"}
                </button>
                <button type="button" className="hr-rep-btn secondary" onClick={handleResetDaily}>
                  <RefreshCw size={14} />
                  All Dates
                </button>
                <button
                  type="button"
                  className="hr-rep-btn secondary"
                  disabled={exportRows.length === 0}
                  onClick={() =>
                    exportRowsToCsv(
                      exportRows,
                      `daily-attendance-${searchDate || "all-dates"}.csv`,
                      startMinutes,
                      endMinutes
                    )
                  }
                >
                  <Download size={14} />
                  Export CSV
                </button>
              </div>
            </form>
          ) : (
            <form className="hr-rep-toolbar" onSubmit={handleMonthlySearch}>
              <div className="hr-rep-field">
                <label htmlFor="rep-monthly-emp">Employee ID / Filter (or ALL)</label>
                <input
                  id="rep-monthly-emp"
                  type="text"
                  list="rep-known-employees"
                  placeholder="ALL or e.g. EMP-1024, 1"
                  value={monthlyEmployeeId}
                  onChange={(e) => setMonthlyEmployeeId(e.target.value)}
                />
              </div>

              <div className="hr-rep-field">
                <label htmlFor="rep-month">Month</label>
                <select
                  id="rep-month"
                  value={selectedMonth}
                  onChange={(e) => setSelectedMonth(Number(e.target.value))}
                >
                  {MONTH_OPTIONS.map((m) => (
                    <option key={m.value} value={m.value}>
                      {m.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="hr-rep-field">
                <label htmlFor="rep-year">Year</label>
                <input
                  id="rep-year"
                  type="number"
                  min="2020"
                  max="2035"
                  value={selectedYear}
                  onChange={(e) => setSelectedYear(Number(e.target.value))}
                  required
                />
              </div>

              <div className="hr-rep-field">
                <label htmlFor="rep-monthly-status">Status Filter</label>
                <select
                  id="rep-monthly-status"
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value)}
                >
                  <option value="ALL">All Statuses</option>
                  <option value="PRESENT">Present Only</option>
                  <option value="ABSENT">Absent Only</option>
                </select>
              </div>

              <div className="hr-rep-btn-row">
                <button type="submit" className="hr-rep-btn primary" disabled={loading}>
                  <Search size={14} />
                  {loading ? "Loading..." : "Generate Report"}
                </button>
                <button
                  type="button"
                  className="hr-rep-btn secondary"
                  disabled={exportRows.length === 0}
                  onClick={() =>
                    exportRowsToCsv(
                      exportRows,
                      `monthly-attendance-emp-${monthlySummary.employeeId}-${monthlySummary.year}-${monthlySummary.month}.csv`,
                      startMinutes,
                      endMinutes
                    )
                  }
                >
                  <Download size={14} />
                  Export CSV
                </button>
              </div>
            </form>
          )}

          <datalist id="rep-known-employees">
            <option value="ALL">All Employees</option>
            {knownEmployees.map((emp) => (
              <option key={emp.employeeId} value={emp.employeeId}>
                {emp.employeeName} ({emp.department})
              </option>
            ))}
          </datalist>

          <div className="hr-rep-shift-bar">
            <div className="hr-rep-shift-inputs">
              <span><strong>Office Timing:</strong></span>
              <label htmlFor="rep-office-start">
                Login
                <input
                  id="rep-office-start"
                  type="time"
                  value={officeStart}
                  onChange={(e) => setOfficeStart(e.target.value || DEFAULT_OFFICE_START)}
                />
              </label>
              <label htmlFor="rep-office-end">
                Logout
                <input
                  id="rep-office-end"
                  type="time"
                  value={officeEnd}
                  onChange={(e) => setOfficeEnd(e.target.value || DEFAULT_OFFICE_END)}
                />
              </label>
            </div>
            <div className="hr-rep-punctuality-chips">
              <span className={`hr-rep-chip ${activePunctuality.lateLogins > 0 ? "warn" : ""}`}>
                Late Logins: <strong>{activePunctuality.lateLogins}</strong>
                {activePunctuality.totalLateLoginMinutes > 0 &&
                  ` (${formatDeltaDuration(activePunctuality.totalLateLoginMinutes)})`}
              </span>
              <span className={`hr-rep-chip ${activePunctuality.earlyLogins > 0 ? "info" : ""}`}>
                Early Logins: <strong>{activePunctuality.earlyLogins}</strong>
              </span>
              <span className={`hr-rep-chip ${activePunctuality.earlyLogouts > 0 ? "warn" : ""}`}>
                Early Logouts: <strong>{activePunctuality.earlyLogouts}</strong>
                {activePunctuality.totalEarlyLogoutMinutes > 0 &&
                  ` (${formatDeltaDuration(activePunctuality.totalEarlyLogoutMinutes)})`}
              </span>
              <span className={`hr-rep-chip ${activePunctuality.lateLogouts > 0 ? "info" : ""}`}>
                Late Logouts: <strong>{activePunctuality.lateLogouts}</strong>
              </span>
            </div>
          </div>

          {notice && <div className="hr-rep-notice">{notice}</div>}

          <div className="hr-rep-progress-wrap">
            <div className="hr-rep-progress-bar" aria-label={`Attendance rate ${attendanceRate}%`}>
              <div className="hr-rep-progress-fill" style={{ width: `${attendanceRate}%` }} />
            </div>
            <div className="hr-rep-progress-legend">
              <span>
                Present: <strong>{activeStats.presentDays}</strong> • Absent:{" "}
                <strong>{activeStats.absentDays}</strong>
              </span>
              <span>
                Total Working Hours:{" "}
                <strong>{formatHours(activeStats.totalWorkingHours)}</strong>
              </span>
            </div>
          </div>

          <div className="hr-rep-table-wrap">
            <table className="hr-rep-table">
              <thead>
                <tr>
                  <th>Employee ID</th>
                  <th>Employee</th>
                  <th>Department</th>
                  <th>Date</th>
                  <th>Check In</th>
                  <th>Check Out</th>
                  <th>Working Hours</th>
                  <th className="is-center">Status</th>
                </tr>
              </thead>
              <tbody>
                {exportRows.length === 0 ? (
                  <tr>
                    <td colSpan={8} className="hr-rep-empty">
                      No attendance records matched your selected date or filters.
                    </td>
                  </tr>
                ) : (
                  exportRows.map((row, idx) => {
                    const isPresent = String(row.status).toUpperCase() === "PRESENT";
                    const checkInTiming = evaluateShiftTiming(row.checkIn, startMinutes, "in");
                    const checkOutTiming = evaluateShiftTiming(row.checkOut, endMinutes, "out");
                    const hoursParts = formatHoursParts(row.workingHours);
                    const displayName = row.employeeName || `Employee #${row.employeeId}`;
                    return (
                      <tr key={`${row.employeeId}-${row.attendanceDate}-${idx}`}>
                        <td>
                          <span className="hr-rep-id-badge">
                            {/^\d+$/.test(String(row.employeeId))
                              ? `#${row.employeeId}`
                              : row.employeeId}
                          </span>
                        </td>
                        <td>
                          <button
                            type="button"
                            className="hr-rep-emp-cell"
                            onClick={() =>
                              navigate(`/hr/employees/${encodeURIComponent(String(row.employeeId))}`, {
                                state: {
                                  employee: {
                                    employeeId: String(row.employeeId),
                                    employeeName: displayName,
                                    department: row.department,
                                    email: row.email,
                                    phoneNumber: row.phoneNumber,
                                  },
                                },
                              })
                            }
                            style={{
                              border: 0,
                              background: "transparent",
                              padding: 0,
                              cursor: "pointer",
                              color: "#12342d",
                              textAlign: "left",
                            }}
                            title={`View ${displayName}'s profile`}
                          >
                            <span className="hr-rep-avatar">
                              {getInitials(displayName, row.employeeId)}
                            </span>
                            <strong style={{ textDecoration: "underline", textDecorationColor: "#b9d4c7", textUnderlineOffset: "3px" }}>
                              {displayName}
                            </strong>
                          </button>
                        </td>
                        <td className="hr-rep-dept">{row.department || "—"}</td>
                        <td className="hr-rep-date">{row.attendanceDate}</td>
                        <td>
                          <div className="hr-rep-time-cell">
                            <span className="hr-rep-time-main">{format12HourTime(row.checkIn)}</span>
                            <span className={`hr-rep-timing-pill ${checkInTiming.tone}`}>
                              {checkInTiming.label}
                            </span>
                          </div>
                        </td>
                        <td>
                          <div className="hr-rep-time-cell">
                            <span className="hr-rep-time-main">{format12HourTime(row.checkOut)}</span>
                            <span className={`hr-rep-timing-pill ${checkOutTiming.tone}`}>
                              {checkOutTiming.label}
                            </span>
                          </div>
                        </td>
                        <td>
                          <div className="hr-rep-time-cell">
                            <span className="hr-rep-time-main">{hoursParts.decimal}</span>
                            <span className="hr-rep-hours-sub">{hoursParts.duration}</span>
                          </div>
                        </td>
                        <td className="is-center">
                          <span className={`hr-rep-status ${isPresent ? "present" : "absent"}`}>
                            {isPresent ? <CheckCircle2 size={12} /> : <XCircle size={12} />}
                            {String(row.status || "UNKNOWN").toUpperCase()}
                          </span>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </HRWorkspaceShell>
  );
}
