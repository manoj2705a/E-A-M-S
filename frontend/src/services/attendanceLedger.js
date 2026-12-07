import { readProvisionedEmployees } from "../pages/hr/EmployeeRegistration";

export const ALL_ATTENDANCE_LEDGER_KEY = "eams_all_employee_attendance_v1";

export const BASELINE_SAMPLE_RECORDS = [
  { employeeId: "1", employeeName: "Manoj Kumar", department: "Engineering", email: "manoj.kumar@company.com", phoneNumber: "9876543210", attendanceDate: "2026-12-05", checkIn: "09:02:00", checkOut: "18:05:00", status: "PRESENT", workingHours: 9.05 },
  { employeeId: "2", employeeName: "Sneha Patel", department: "Human Resources", email: "sneha.patel@company.com", phoneNumber: "9820112233", attendanceDate: "2026-12-05", checkIn: "09:10:00", checkOut: "17:40:00", status: "PRESENT", workingHours: 8.5 },
  { employeeId: "3", employeeName: "Rahul Verma", department: "Finance", email: "rahul.verma@company.com", phoneNumber: "9811445566", attendanceDate: "2026-12-05", checkIn: null, checkOut: null, status: "ABSENT", workingHours: 0 },
  { employeeId: "4", employeeName: "Divya Menon", department: "Operations", email: "divya.menon@company.com", phoneNumber: "9845098765", attendanceDate: "2026-12-05", checkIn: "09:20:00", checkOut: "18:00:00", status: "PRESENT", workingHours: 8.67 },
  { employeeId: "1", employeeName: "Manoj Kumar", department: "Engineering", email: "manoj.kumar@company.com", phoneNumber: "9876543210", attendanceDate: "2026-12-04", checkIn: "08:58:00", checkOut: "17:58:00", status: "PRESENT", workingHours: 9.0 },
  { employeeId: "2", employeeName: "Sneha Patel", department: "Human Resources", email: "sneha.patel@company.com", phoneNumber: "9820112233", attendanceDate: "2026-12-04", checkIn: null, checkOut: null, status: "ABSENT", workingHours: 0 },
  { employeeId: "3", employeeName: "Rahul Verma", department: "Finance", email: "rahul.verma@company.com", phoneNumber: "9811445566", attendanceDate: "2026-12-04", checkIn: "09:05:00", checkOut: "17:35:00", status: "PRESENT", workingHours: 8.5 },
  { employeeId: "4", employeeName: "Divya Menon", department: "Operations", email: "divya.menon@company.com", phoneNumber: "9845098765", attendanceDate: "2026-12-04", checkIn: "09:15:00", checkOut: "17:45:00", status: "PRESENT", workingHours: 8.5 },
  { employeeId: "1", employeeName: "Manoj Kumar", department: "Engineering", email: "manoj.kumar@company.com", phoneNumber: "9876543210", attendanceDate: "2026-12-03", checkIn: "09:12:00", checkOut: "18:12:00", status: "PRESENT", workingHours: 9.0 },
  { employeeId: "1", employeeName: "Manoj Kumar", department: "Engineering", email: "manoj.kumar@company.com", phoneNumber: "9876543210", attendanceDate: "2026-12-02", checkIn: null, checkOut: null, status: "ABSENT", workingHours: 0 },
  { employeeId: "1", employeeName: "Manoj Kumar", department: "Engineering", email: "manoj.kumar@company.com", phoneNumber: "9876543210", attendanceDate: "2026-12-01", checkIn: "09:00:00", checkOut: "17:30:00", status: "PRESENT", workingHours: 8.5 },
];

export function getLocalIsoDate(dateObj = new Date()) {
  const y = dateObj.getFullYear();
  const m = String(dateObj.getMonth() + 1).padStart(2, "0");
  const d = String(dateObj.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function isoTo24HourTime(isoString) {
  if (!isoString) return null;
  const dt = new Date(isoString);
  if (Number.isNaN(dt.getTime())) return null;
  const hh = String(dt.getHours()).padStart(2, "0");
  const mm = String(dt.getMinutes()).padStart(2, "0");
  const ss = String(dt.getSeconds()).padStart(2, "0");
  return `${hh}:${mm}:${ss}`;
}

export function format12HourTime(timeValue) {
  if (!timeValue) return "—";
  const match = String(timeValue).trim().match(/^(\d{1,2}):(\d{2})(?::\d{2})?$/);
  if (!match) {
    const dt = new Date(timeValue);
    if (Number.isNaN(dt.getTime())) return String(timeValue);
    return dt.toLocaleTimeString("en-US", {
      hour: "2-digit",
      minute: "2-digit",
      hour12: true,
    });
  }
  const h = Number(match[1]);
  const m = Number(match[2]);
  if (!Number.isFinite(h) || !Number.isFinite(m) || h < 0 || h > 23 || m < 0 || m > 59) {
    return String(timeValue);
  }
  const suffix = h >= 12 ? "PM" : "AM";
  const hour12 = h % 12 || 12;
  return `${String(hour12).padStart(2, "0")}:${String(m).padStart(2, "0")} ${suffix}`;
}

export function computeNetWorkingHoursDecimal(attendanceState) {
  if (!attendanceState?.checkInTime || !attendanceState?.checkOutTime) {
    return 0;
  }
  const startMs = new Date(attendanceState.checkInTime).getTime();
  const endMs = new Date(attendanceState.checkOutTime).getTime();
  if (Number.isNaN(startMs) || Number.isNaN(endMs) || endMs <= startMs) {
    return 0;
  }

  let lunchMs = 0;
  if (attendanceState.lunchOutTime) {
    const lStart = new Date(attendanceState.lunchOutTime).getTime();
    const lEnd = attendanceState.lunchInTime
      ? new Date(attendanceState.lunchInTime).getTime()
      : endMs;
    if (!Number.isNaN(lStart) && !Number.isNaN(lEnd) && lEnd > lStart) {
      lunchMs = lEnd - lStart;
    }
  }

  const netHours = Math.max(0, endMs - startMs - lunchMs) / 3600000;
  return Math.round(netHours * 100) / 100;
}

function makeRecordKey(employeeId, date) {
  return `${String(employeeId || "").trim().toLowerCase()}__${String(date || "").trim()}`;
}

function readLedgerMap() {
  try {
    const raw = localStorage.getItem(ALL_ATTENDANCE_LEDGER_KEY);
    const parsed = raw ? JSON.parse(raw) : {};
    return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
  } catch {
    return {};
  }
}

export function upsertEmployeeAttendanceLedger(attendanceState, employee) {
  const empId = String(employee?.employeeId || "").trim();
  if (!empId || empId === "GUEST" || empId === "—") {
    return;
  }

  const date = attendanceState?.date || getLocalIsoDate();
  const key = makeRecordKey(empId, date);
  const map = readLedgerMap();

  if (!attendanceState?.checkInTime) {
    delete map[key];
  } else {
    map[key] = {
      employeeId: empId,
      employeeName: employee.employeeName || `Employee ${empId}`,
      department: employee.department || "General",
      email: employee.email || "",
      phoneNumber: employee.phoneNumber || "",
      attendanceDate: date,
      checkIn: isoTo24HourTime(attendanceState.checkInTime),
      checkOut: isoTo24HourTime(attendanceState.checkOutTime),
      lunchOut: isoTo24HourTime(attendanceState.lunchOutTime),
      lunchIn: isoTo24HourTime(attendanceState.lunchInTime),
      workingHours: computeNetWorkingHoursDecimal(attendanceState),
      status: "PRESENT",
      location: attendanceState.checkInLocation?.address || "",
      cameraVerified: Boolean(attendanceState.cameraVerified),
      source: "PORTAL",
      updatedAt: new Date().toISOString(),
    };
  }

  try {
    localStorage.setItem(ALL_ATTENDANCE_LEDGER_KEY, JSON.stringify(map));
  } catch {
    // Ignore storage quota issues
  }
}

export function readAllRecordedAttendance() {
  const map = { ...readLedgerMap() };

  // Also backfill from any existing per-employee scoped history keys
  for (const emp of readProvisionedEmployees()) {
    if (!emp?.employeeId) continue;
    const empKey = String(emp.employeeId).trim().toLowerCase().replace(/[^a-z0-9_-]/g, "_");
    try {
      const rawHist = localStorage.getItem(`eams_attendance_history_${empKey}`);
      const hist = rawHist ? JSON.parse(rawHist) : [];
      if (!Array.isArray(hist)) continue;
      for (const item of hist) {
        if (!item?.date || !item?.checkInTime) continue;
        const ledgerKey = makeRecordKey(emp.employeeId, item.date);
        if (!map[ledgerKey]) {
          map[ledgerKey] = {
            employeeId: String(emp.employeeId),
            employeeName: emp.employeeName || `Employee ${emp.employeeId}`,
            department: emp.department || "General",
            email: emp.email || "",
            phoneNumber: emp.phoneNumber || "",
            attendanceDate: item.date,
            checkIn: isoTo24HourTime(item.checkInTime),
            checkOut: isoTo24HourTime(item.checkOutTime),
            lunchOut: isoTo24HourTime(item.lunchOutTime),
            lunchIn: isoTo24HourTime(item.lunchInTime),
            workingHours: computeNetWorkingHoursDecimal(item),
            status: "PRESENT",
            location: item.checkInLocation?.address || "",
            cameraVerified: Boolean(item.cameraVerified),
            source: "PORTAL",
            updatedAt: item.verifiedAt || item.checkInTime,
          };
        }
      }
    } catch {
      // Ignore malformed legacy entry
    }
  }

  return Object.values(map).sort((a, b) => {
    const dateCmp = String(b.attendanceDate || "").localeCompare(String(a.attendanceDate || ""));
    if (dateCmp !== 0) return dateCmp;
    return String(b.updatedAt || "").localeCompare(String(a.updatedAt || ""));
  });
}

function buildDirectoryIndex() {
  const index = new Map();
  for (const sample of BASELINE_SAMPLE_RECORDS) {
    const key = String(sample.employeeId).trim().toLowerCase();
    if (!index.has(key)) {
      index.set(key, {
        employeeId: String(sample.employeeId),
        employeeName: sample.employeeName,
        department: sample.department,
        email: sample.email,
        phoneNumber: sample.phoneNumber,
      });
    }
  }
  for (const emp of readProvisionedEmployees()) {
    if (!emp?.employeeId) continue;
    const key = String(emp.employeeId).trim().toLowerCase();
    index.set(key, {
      employeeId: String(emp.employeeId),
      employeeName: emp.employeeName || `Employee ${emp.employeeId}`,
      department: emp.department || "General",
      email: emp.email || "",
      phoneNumber: emp.phoneNumber || "",
    });
  }
  for (const row of readAllRecordedAttendance()) {
    if (!row?.employeeId) continue;
    const key = String(row.employeeId).trim().toLowerCase();
    const prev = index.get(key) || {};
    index.set(key, {
      employeeId: String(row.employeeId),
      employeeName: row.employeeName || prev.employeeName || `Employee ${row.employeeId}`,
      department: row.department || prev.department || "General",
      email: row.email || prev.email || "",
      phoneNumber: row.phoneNumber || prev.phoneNumber || "",
    });
  }
  return index;
}

export function listKnownEmployees() {
  return Array.from(buildDirectoryIndex().values());
}

function normalizeBackendRow(row, dirIndex) {
  const empIdStr = String(row.employeeId ?? "").trim();
  const meta = dirIndex.get(empIdStr.toLowerCase()) || {};
  return {
    employeeId: empIdStr,
    employeeName: row.employeeName || meta.employeeName || `Employee #${empIdStr}`,
    department: row.department || meta.department || "—",
    email: row.email || meta.email || "",
    phoneNumber: row.phoneNumber || meta.phoneNumber || "",
    attendanceDate: row.attendanceDate,
    checkIn: row.checkIn || null,
    checkOut: row.checkOut || null,
    status: row.status || (row.checkIn ? "PRESENT" : "ABSENT"),
    workingHours: Number(row.workingHours || 0),
    source: "DB",
  };
}

function matchesEmployeeFilter(row, query) {
  const q = String(query || "").trim().toLowerCase();
  if (!q || q === "all") return true;
  const idMatch = String(row.employeeId || "").toLowerCase() === q;
  const partialIdMatch = String(row.employeeId || "").toLowerCase().includes(q);
  const nameMatch = String(row.employeeName || "").toLowerCase().includes(q);
  const deptMatch = String(row.department || "").toLowerCase().includes(q);
  return idMatch || partialIdMatch || nameMatch || deptMatch;
}

export function getMergedDailyAttendance({
  backendRows = [],
  date = null,
  query = "",
  includeSample = true,
} = {}) {
  const dirIndex = buildDirectoryIndex();
  const rowMap = new Map();
  const targetDate = String(date || "").trim();
  const today = getLocalIsoDate();

  if (includeSample) {
    for (const row of BASELINE_SAMPLE_RECORDS) {
      if (targetDate && row.attendanceDate !== targetDate) continue;
      rowMap.set(makeRecordKey(row.employeeId, row.attendanceDate), {
        ...row,
        source: "SAMPLE",
      });
    }
  }

  for (const raw of backendRows) {
    const normalized = normalizeBackendRow(raw, dirIndex);
    if (targetDate && normalized.attendanceDate !== targetDate) continue;
    rowMap.set(makeRecordKey(normalized.employeeId, normalized.attendanceDate), normalized);
  }

  // Newly HR-registered employees show up on today's report (ABSENT until they check in)
  if (!targetDate || targetDate === today) {
    for (const emp of readProvisionedEmployees()) {
      if (!emp?.employeeId) continue;
      const key = makeRecordKey(emp.employeeId, today);
      if (!rowMap.has(key)) {
        rowMap.set(key, {
          employeeId: String(emp.employeeId),
          employeeName: emp.employeeName || `Employee ${emp.employeeId}`,
          department: emp.department || "General",
          email: emp.email || "",
          phoneNumber: emp.phoneNumber || "",
          attendanceDate: today,
          checkIn: null,
          checkOut: null,
          workingHours: 0,
          status: "ABSENT",
          source: "PORTAL",
        });
      }
    }
  }

  // Real Employee Portal punches override with live check-in/lunch/check-out data
  for (const row of readAllRecordedAttendance()) {
    if (targetDate && row.attendanceDate !== targetDate) continue;
    rowMap.set(makeRecordKey(row.employeeId, row.attendanceDate), {
      ...row,
      source: "PORTAL",
    });
  }

  const all = Array.from(rowMap.values()).filter((row) =>
    matchesEmployeeFilter(row, query)
  );

  all.sort((a, b) => {
    const dateCmp = String(b.attendanceDate || "").localeCompare(String(a.attendanceDate || ""));
    if (dateCmp !== 0) return dateCmp;
    const statusOrder = (r) => (String(r.status).toUpperCase() === "PRESENT" ? 0 : 1);
    const sCmp = statusOrder(a) - statusOrder(b);
    if (sCmp !== 0) return sCmp;
    return String(a.employeeName || "").localeCompare(String(b.employeeName || ""));
  });

  return all;
}

export function getMergedMonthlyAttendance({
  backendRows = [],
  employeeQuery = "",
  year,
  month,
} = {}) {
  const dirIndex = buildDirectoryIndex();
  const monthPrefix = `${year}-${String(month).padStart(2, "0")}`;
  const rowMap = new Map();

  for (const row of BASELINE_SAMPLE_RECORDS) {
    if (!String(row.attendanceDate || "").startsWith(monthPrefix)) continue;
    rowMap.set(makeRecordKey(row.employeeId, row.attendanceDate), {
      ...row,
      source: "SAMPLE",
    });
  }

  for (const raw of backendRows) {
    const normalized = normalizeBackendRow(raw, dirIndex);
    if (!String(normalized.attendanceDate || "").startsWith(monthPrefix)) continue;
    rowMap.set(makeRecordKey(normalized.employeeId, normalized.attendanceDate), normalized);
  }

  for (const row of readAllRecordedAttendance()) {
    if (!String(row.attendanceDate || "").startsWith(monthPrefix)) continue;
    rowMap.set(makeRecordKey(row.employeeId, row.attendanceDate), {
      ...row,
      source: "PORTAL",
    });
  }

  const today = getLocalIsoDate();
  if (today.startsWith(monthPrefix)) {
    for (const emp of readProvisionedEmployees()) {
      if (!emp?.employeeId) continue;
      const key = makeRecordKey(emp.employeeId, today);
      if (!rowMap.has(key)) {
        rowMap.set(key, {
          employeeId: String(emp.employeeId),
          employeeName: emp.employeeName || `Employee ${emp.employeeId}`,
          department: emp.department || "General",
          email: emp.email || "",
          phoneNumber: emp.phoneNumber || "",
          attendanceDate: today,
          checkIn: null,
          checkOut: null,
          workingHours: 0,
          status: "ABSENT",
          source: "PORTAL",
        });
      }
    }
  }

  const q = String(employeeQuery || "").trim().toLowerCase();
  const filtered = Array.from(rowMap.values()).filter((row) => {
    if (!q || q === "all") return true;
    const exactId = String(row.employeeId || "").toLowerCase() === q;
    const partialId = String(row.employeeId || "").toLowerCase().includes(q);
    const nameMatch = String(row.employeeName || "").toLowerCase().includes(q);
    return exactId || partialId || nameMatch;
  });

  filtered.sort((a, b) =>
    String(b.attendanceDate || "").localeCompare(String(a.attendanceDate || ""))
  );

  return filtered;
}
