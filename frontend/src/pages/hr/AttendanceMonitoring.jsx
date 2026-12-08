
import React, {
  useCallback,
  useEffect,
  useMemo,
  useState,
} from "react";

import {
  Search,
  CalendarDays,
  RefreshCw,
  AlertCircle,
  Clock,
  Users,
  CheckCircle2,
} from "lucide-react";

import api from "../../services/api";
import "./AttendanceMonitoring.css";

// Get employee name
function getEmployeeName(record) {
  return (
    record.employeeName ||
    record.employee?.employeeName ||
    record.employee?.name ||
    record.name ||
    "Unknown Employee"
  );
}

// Get employee ID
function getEmployeeId(record) {
  return (
    record.employeeId ||
    record.employee?.employeeId ||
    record.employee?.id ||
    "Not available"
  );
}

// Get department
function getDepartment(record) {
  return (
    record.department ||
    record.employee?.department ||
    "Not available"
  );
}

// Backend timing status
function getAttendanceStatus(record) {
  return record.timingStatus || "Unknown";
}

// Format punch time (Instant or LocalTime)
function formatTime(value) {
  if (!value) return "—";

  // LocalTime format: 09:00:00
  if (/^\d{2}:\d{2}(:\d{2})?$/.test(value)) {
    const [hours, minutes] = value.split(":");

    const date = new Date();
    date.setHours(Number(hours), Number(minutes), 0, 0);

    return date.toLocaleTimeString("en-IN", {
      hour: "2-digit",
      minute: "2-digit",
      hour12: true,
    });
  }

  // Instant format
  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return String(value);
  }

  return date.toLocaleTimeString("en-IN", {
    hour: "2-digit",
    minute: "2-digit",
    hour12: true,
  });
}

// Format attendance date
function formatDate(value) {
  if (!value) return "—";

  // Avoid timezone shifts for LocalDate strings
  const dateString = String(value).slice(0, 10);
  const parts = dateString.split("-");

  if (parts.length === 3) {
    const [year, month, day] = parts;

    if (year.length === 4) {
      const date = new Date(
        Number(year),
        Number(month) - 1,
        Number(day)
      );

      if (!Number.isNaN(date.getTime())) {
        return date.toLocaleDateString("en-IN", {
          day: "2-digit",
          month: "short",
          year: "numeric",
        });
      }
    }
  }

  return String(value);
}

// Get date for filtering
function getDateValue(record) {
  return String(
    record.attendanceDate ||
    record.date ||
    record.punchedAt ||
    ""
  ).slice(0, 10);
}

function AttendanceMonitoring() {
  const [records, setRecords] = useState([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [dateFilter, setDateFilter] = useState("");
  const [departmentFilter, setDepartmentFilter] = useState("All");
  const [statusFilter, setStatusFilter] = useState("All");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Fetch attendance records from backend
  const fetchAttendance = useCallback(async () => {
    try {
      setLoading(true);
      setError("");

      const response = await api.get(
        "/api/hr/attendance/reports",
        {
          params: {
            fromDate: dateFilter || undefined,
            toDate: dateFilter || undefined,
            page: 0,
            size: 100,
          },
        }
      );

      setRecords(
        Array.isArray(response.data?.records)
          ? response.data.records
          : []
      );
    } catch (err) {
      console.error("Attendance loading error:", err);

      setError(
        err.response?.data?.message ||
          "Unable to load attendance records. Please try again."
      );

      setRecords([]);
    } finally {
      setLoading(false);
    }
  }, [dateFilter]);

  // Load records initially and whenever date changes
  useEffect(() => {
    fetchAttendance();
  }, [fetchAttendance]);

  // Get department options
  const departments = useMemo(() => {
    const values = records
      .map((record) => getDepartment(record))
      .filter((value) => value !== "Not available");

    return ["All", ...new Set(values)];
  }, [records]);

  // Filter attendance records
  const filteredRecords = useMemo(() => {
    return records.filter((record) => {
      const name = getEmployeeName(record).toLowerCase();
      const employeeId = String(
        getEmployeeId(record)
      ).toLowerCase();

      const department = getDepartment(record);
      const status = getAttendanceStatus(record);

      const search = searchTerm.trim().toLowerCase();

      const matchesSearch =
        name.includes(search) ||
        employeeId.includes(search);

      const matchesDate =
        !dateFilter ||
        getDateValue(record) === dateFilter;

      const matchesDepartment =
        departmentFilter === "All" ||
        department === departmentFilter;

      const matchesStatus =
        statusFilter === "All" ||
        status === statusFilter;

      return (
        matchesSearch &&
        matchesDate &&
        matchesDepartment &&
        matchesStatus
      );
    });
  }, [
    records,
    searchTerm,
    dateFilter,
    departmentFilter,
    statusFilter,
  ]);

  // Attendance statistics
  const totalPunches = filteredRecords.length;

  const uniqueEmployees = new Set(
    filteredRecords.map(getEmployeeId)
  ).size;

  const earlyCount = filteredRecords.filter(
    (record) => record.timingStatus === "EARLY"
  ).length;

  const onTimeCount = filteredRecords.filter(
    (record) => record.timingStatus === "ON_TIME"
  ).length;

  const lateCount = filteredRecords.filter(
    (record) => record.timingStatus === "LATE"
  ).length;

  // Clear all filters
  const clearFilters = () => {
    setSearchTerm("");
    setDateFilter("");
    setDepartmentFilter("All");
    setStatusFilter("All");
  };

  return (
    <main className="attendance-monitoring-page">

      {/* Page Header */}
      <div className="attendance-monitoring-header">
        <div>
          <h1>Attendance Monitoring</h1>
          <p>
            Monitor and review employee attendance records
          </p>
        </div>

        <button
          type="button"
          className="attendance-refresh-button"
          onClick={fetchAttendance}
          disabled={loading}
        >
          <RefreshCw size={17} />
          Refresh
        </button>
      </div>

      {/* Attendance Statistics */}
      <section className="attendance-stat-grid">

        <article className="attendance-stat-card">
          <div className="attendance-stat-icon total">
            <Users size={23} />
          </div>

          <div>
            <p>Total Punches</p>
            <h2>{totalPunches}</h2>
          </div>
        </article>

        <article className="attendance-stat-card">
          <div className="attendance-stat-icon present">
            <Users size={23} />
          </div>

          <div>
            <p>Employees</p>
            <h2>{uniqueEmployees}</h2>
          </div>
        </article>

        <article className="attendance-stat-card">
          <div className="attendance-stat-icon present">
            <CheckCircle2 size={23} />
          </div>

          <div>
            <p>Early</p>
            <h2>{earlyCount}</h2>
          </div>
        </article>

        <article className="attendance-stat-card">
          <div className="attendance-stat-icon present">
            <Clock size={23} />
          </div>

          <div>
            <p>On Time</p>
            <h2>{onTimeCount}</h2>
          </div>
        </article>

        <article className="attendance-stat-card">
          <div className="attendance-stat-icon late">
            <Clock size={23} />
          </div>

          <div>
            <p>Late</p>
            <h2>{lateCount}</h2>
          </div>
        </article>

      </section>

      {/* Attendance Records */}
      <section className="attendance-record-section">

        <div className="attendance-record-heading">
          <div>
            <h2>Attendance Records</h2>
            <p>
              Find attendance records using the filters below
            </p>
          </div>

          <span className="attendance-record-count">
            {filteredRecords.length} records
          </span>
        </div>

        {/* Filters */}
        <div className="attendance-filter-row">

          <div className="attendance-search-box">
            <Search size={19} />

            <input
              type="text"
              placeholder="Search employee name or ID"
              value={searchTerm}
              onChange={(event) =>
                setSearchTerm(event.target.value)
              }
            />
          </div>

          <div className="attendance-date-box">
            <CalendarDays size={18} />

            <input
              type="date"
              aria-label="Filter by attendance date"
              value={dateFilter}
              onChange={(event) =>
                setDateFilter(event.target.value)
              }
            />
          </div>

          <select
            value={departmentFilter}
            onChange={(event) =>
              setDepartmentFilter(event.target.value)
            }
            aria-label="Filter by department"
          >
            {departments.map((department) => (
              <option key={department} value={department}>
                {department === "All"
                  ? "All Departments"
                  : department}
              </option>
            ))}
          </select>

          <select
            value={statusFilter}
            onChange={(event) =>
              setStatusFilter(event.target.value)
            }
            aria-label="Filter by timing status"
          >
            <option value="All">All Timing Statuses</option>
            <option value="EARLY">Early</option>
            <option value="ON_TIME">On Time</option>
            <option value="LATE">Late</option>
          </select>

          <button
            type="button"
            className="attendance-clear-button"
            onClick={clearFilters}
          >
            Clear
          </button>

        </div>

        {/* Loading */}
        {loading && (
          <div className="attendance-message">
            <RefreshCw
              size={23}
              className="attendance-loading-icon"
            />

            <p>Loading attendance records...</p>
          </div>
        )}

        {/* Error */}
        {!loading && error && (
          <div className="attendance-message attendance-error">
            <AlertCircle size={24} />

            <p>{error}</p>

            <button
              type="button"
              onClick={fetchAttendance}
            >
              Try Again
            </button>
          </div>
        )}

        {/* Empty State */}
        {!loading &&
          !error &&
          filteredRecords.length === 0 && (
            <div className="attendance-message">
              <CalendarDays size={27} />

              <p>
                {records.length === 0
                  ? "No attendance records are available."
                  : "No records match the selected filters."}
              </p>
            </div>
          )}

        {/* Attendance Table */}
        {!loading &&
          !error &&
          filteredRecords.length > 0 && (
            <div className="attendance-table-wrapper">

              <table className="attendance-table">

                <thead>
                  <tr>
                    <th>Employee</th>
                    <th>Employee ID</th>
                    <th>Department</th>
                    <th>Date</th>
                    <th>Punch Type</th>
                    <th>Punch Time</th>
                    <th>Scheduled Time</th>
                    <th>Timing Status</th>
                    <th>Minutes Early/Late</th>
                  </tr>
                </thead>

                <tbody>
                  {filteredRecords.map((record, index) => {
                    const status =
                      getAttendanceStatus(record);

                    return (
                      <tr
                        key={`${record.employeeId}-${record.punchedAt}-${index}`}
                      >
                        <td>{getEmployeeName(record)}</td>

                        <td>{getEmployeeId(record)}</td>

                        <td>{getDepartment(record)}</td>

                        <td>
                          {formatDate(record.attendanceDate)}
                        </td>

                        <td>
                          {record.punchType || "—"}
                        </td>

                        <td>
                          {formatTime(record.punchedAt)}
                        </td>

                        <td>
                          {formatTime(record.scheduledTime)}
                        </td>

                        <td>
                          <span
                            className={`attendance-status-badge ${
                              status === "LATE"
                                ? "attendance-status-late"
                                : status === "EARLY" ||
                                  status === "ON_TIME"
                                ? "attendance-status-present"
                                : "attendance-status-unknown"
                            }`}
                          >
                            {status}
                          </span>
                        </td>

                        <td>
                          {record.minutesEarlyOrLate ?? "—"}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>

              </table>
            </div>
          )}

      </section>
    </main>
  );
}

export default AttendanceMonitoring;
