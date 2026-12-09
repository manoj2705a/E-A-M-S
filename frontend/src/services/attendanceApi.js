import api from "./api";
import {
  computeNetWorkingHoursDecimal,
  isoTo24HourTime,
} from "./attendanceLedger";

export const PUNCH_TYPE = {
  MORNING: "MORNING",
  LUNCH: "LUNCH",
  LUNCH_END: "LUNCH_END",
  EVENING: "EVENING",
};

export const PUNCH_META = {
  [PUNCH_TYPE.MORNING]: {
    punchType: PUNCH_TYPE.MORNING,
    title: "Check In",
    modalTitle: "Live Camera Check-In Verification",
    buttonText: "Verify Live & Check In",
    stateField: "checkInTime",
  },
  [PUNCH_TYPE.LUNCH]: {
    punchType: PUNCH_TYPE.LUNCH,
    title: "Lunch Out",
    modalTitle: "Live Camera Lunch Out Verification",
    buttonText: "Verify Live & Mark Lunch Out",
    stateField: "lunchOutTime",
  },
  [PUNCH_TYPE.LUNCH_END]: {
    punchType: PUNCH_TYPE.LUNCH_END,
    title: "Lunch In",
    modalTitle: "Live Camera Lunch In Verification",
    buttonText: "Verify Live & Mark Lunch In",
    stateField: "lunchInTime",
  },
  [PUNCH_TYPE.EVENING]: {
    punchType: PUNCH_TYPE.EVENING,
    title: "Check Out",
    modalTitle: "Live Camera Check-Out Verification",
    buttonText: "Verify Live & Check Out",
    stateField: "checkOutTime",
  },
};

export function extractApiErrorMessage(err, fallback = "Unable to complete request.") {
  const status = err?.response?.status;
  const data = err?.response?.data;

  if (data?.fieldErrors && typeof data.fieldErrors === "object") {
    const details = Object.values(data.fieldErrors).filter(Boolean);
    if (details.length > 0) {
      return details.join(" ");
    }
  }

  if (typeof data?.message === "string" && data.message.trim()) {
    return data.message;
  }

  if (typeof data === "string" && data.trim()) {
    return data;
  }

  if (status === 401) {
    return "Your session has expired. Please log in again.";
  }

  if (!err?.response) {
    return "Unable to reach the backend server. Please verify Spring Boot is running.";
  }

  return err?.message || fallback;
}

export async function recordAttendancePunch({ punchType, latitude, longitude, photoBlob }) {
  if (!punchType || !PUNCH_META[punchType]) {
    throw new Error("Invalid punch type.");
  }
  if (!photoBlob) {
    throw new Error("Live camera frame is required to record attendance.");
  }
  if (
    typeof latitude !== "number" ||
    typeof longitude !== "number" ||
    !Number.isFinite(latitude) ||
    !Number.isFinite(longitude)
  ) {
    throw new Error("Exact GPS coordinates are required to record attendance.");
  }

  const formData = new FormData();
  formData.append("punchType", punchType);
  formData.append("latitude", String(latitude));
  formData.append("longitude", String(longitude));
  formData.append("photo", photoBlob, `punch-${punchType.toLowerCase()}.jpg`);

  const { data } = await api.post("/api/attendance/punches", formData);
  return data;
}

export async function fetchEmployeePunchHistory({ startDate, endDate } = {}) {
  const params = {};
  if (startDate) params.startDate = startDate;
  if (endDate) params.endDate = endDate;

  const { data } = await api.get("/api/attendance/punches", { params });
  return Array.isArray(data) ? data : [];
}

function buildLocationFromPunch(punch, existingLocation) {
  if (typeof punch?.latitude !== "number" || typeof punch?.longitude !== "number") {
    return existingLocation || null;
  }
  const latFixed = Number(punch.latitude.toFixed(6));
  const lngFixed = Number(punch.longitude.toFixed(6));

  if (
    existingLocation &&
    typeof existingLocation.latitude === "number" &&
    typeof existingLocation.longitude === "number" &&
    Math.abs(existingLocation.latitude - latFixed) < 1e-4 &&
    Math.abs(existingLocation.longitude - lngFixed) < 1e-4 &&
    existingLocation.address
  ) {
    return existingLocation;
  }

  return {
    latitude: latFixed,
    longitude: lngFixed,
    accuracy: null,
    address: `Lat ${latFixed}, Lng ${lngFixed}`,
    capturedAt: punch.punchedAt || new Date().toISOString(),
  };
}

export function groupPunchesByDate(punches = [], existingRecords = []) {
  const existingMap = new Map();
  for (const row of existingRecords) {
    if (row?.date) existingMap.set(row.date, row);
  }

  const dayMap = new Map();

  for (const punch of punches) {
    const date = punch?.attendanceDate;
    if (!date) continue;

    const existing = existingMap.get(date);
    if (!dayMap.has(date)) {
      dayMap.set(date, {
        date,
        checkInTime: null,
        lunchOutTime: null,
        lunchInTime: null,
        checkOutTime: null,
        cameraVerified: true,
        verifiedPeopleCount: 1,
        verifiedAt: null,
        checkInLocation: existing?.checkInLocation || null,
        serverPunches: {},
      });
    }

    const dayEntry = dayMap.get(date);
    const meta = PUNCH_META[punch.punchType];
    if (meta && punch.punchedAt) {
      dayEntry[meta.stateField] = punch.punchedAt;
    }

    if (punch.punchType === PUNCH_TYPE.MORNING || !dayEntry.checkInLocation) {
      dayEntry.checkInLocation = buildLocationFromPunch(punch, existing?.checkInLocation);
      if (punch.punchType === PUNCH_TYPE.MORNING) {
        dayEntry.verifiedAt = punch.punchedAt;
      }
    } else if (!dayEntry.verifiedAt && punch.punchedAt) {
      dayEntry.verifiedAt = punch.punchedAt;
    }

    if (punch.punchType) {
      dayEntry.serverPunches[punch.punchType] = {
        id: punch.id,
        timingStatus: punch.timingStatus,
        minutesEarlyOrLate: punch.minutesEarlyOrLate,
        scheduledTime: punch.scheduledTime,
      };
    }
  }

  return Array.from(dayMap.values()).sort((a, b) =>
    String(b.date || "").localeCompare(String(a.date || ""))
  );
}

export function formatPunchSuccessMessage(punchType, response, formattedClock, location) {
  const title = PUNCH_META[punchType]?.title || "Attendance";
  const statusTag = response?.timingStatus
    ? ` (${String(response.timingStatus).replace("_", " ")}${
        Number(response.minutesEarlyOrLate || 0) > 0
          ? ` by ${response.minutesEarlyOrLate}m`
          : ""
      })`
    : "";
  const gpsNote = location ? " & exact GPS location" : "";
  return `${title} recorded at ${formattedClock}${statusTag} via live camera (1 person)${gpsNote}.`;
}

export async function fetchHrAttendanceReportsPage({
  fromDate,
  toDate,
  employeeId,
  department,
  punchType,
  timingStatus,
  page = 0,
  size = 100,
} = {}) {
  const params = { page, size };
  if (fromDate) params.fromDate = fromDate;
  if (toDate) params.toDate = toDate;
  if (employeeId) params.employeeId = employeeId;
  if (department) params.department = department;
  if (punchType) params.punchType = punchType;
  if (timingStatus) params.timingStatus = timingStatus;

  const { data } = await api.get("/api/hr/attendance/reports", { params });
  return data;
}

export async function fetchAllHrAttendanceReports(filters = {}, maxPages = 10) {
  const allRecords = [];
  let page = 0;
  let lastResponse = null;

  while (page < maxPages) {
    const response = await fetchHrAttendanceReportsPage({
      ...filters,
      page,
      size: 100,
    });
    lastResponse = response;
    if (Array.isArray(response?.records)) {
      allRecords.push(...response.records);
    }
    if (!response?.hasNext) {
      break;
    }
    page += 1;
  }

  return {
    ...(lastResponse || {}),
    records: allRecords,
  };
}

export function groupReportRowsByEmployeeAndDate(reportRows = []) {
  const map = new Map();

  for (const row of reportRows) {
    const empId = String(row?.employeeId || "").trim();
    const date = row?.attendanceDate;
    if (!empId || !date) continue;

    const key = `${empId.toLowerCase()}__${date}`;
    if (!map.has(key)) {
      map.set(key, {
        employeeId: empId,
        employeeName: row.employeeName || `Employee ${empId}`,
        department: row.department || "—",
        attendanceDate: date,
        checkInTime: null,
        lunchOutTime: null,
        lunchInTime: null,
        checkOutTime: null,
      });
    }

    const entry = map.get(key);
    const meta = PUNCH_META[row.punchType];
    if (meta && row.punchedAt) {
      entry[meta.stateField] = row.punchedAt;
    }
  }

  return Array.from(map.values()).map((entry) => ({
    employeeId: entry.employeeId,
    employeeName: entry.employeeName,
    department: entry.department,
    attendanceDate: entry.attendanceDate,
    checkIn: isoTo24HourTime(entry.checkInTime),
    lunchOut: isoTo24HourTime(entry.lunchOutTime),
    lunchIn: isoTo24HourTime(entry.lunchInTime),
    checkOut: isoTo24HourTime(entry.checkOutTime),
    workingHours: computeNetWorkingHoursDecimal(entry),
    status: "PRESENT",
    source: "DB",
  }));
}

const attendanceApi = {
  getHRReports: (params = {}) => api.get("/api/hr/attendance/reports", { params }),
  getEmployeeAttendance: (employeeId, params = {}) =>
    api.get(`/api/hr/employees/${encodeURIComponent(employeeId)}/attendance`, { params }),
  getDailyAttendance: (params = {}) => api.get("/api/attendance/daily", { params }),
  getMonthlyAttendance: (params = {}) => api.get("/api/attendance/monthly", { params }),
  recordAttendancePunch,
  fetchEmployeePunchHistory,
  fetchHrAttendanceReportsPage,
  fetchAllHrAttendanceReports,
  groupReportRowsByEmployeeAndDate,
  groupPunchesByDate,
  extractApiErrorMessage,
  formatPunchSuccessMessage,
};

export { attendanceApi };
export default attendanceApi;
