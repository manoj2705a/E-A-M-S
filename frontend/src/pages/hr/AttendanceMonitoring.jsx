
import React, { useEffect, useMemo, useState } from "react";
import {
  Search,
  CalendarDays,
  RefreshCw,
  AlertCircle,
  Clock,
  Users,
  CheckCircle2,
  XCircle,
  Coffee,
} from "lucide-react";
import api from "../../services/api";
import "./AttendanceMonitoring.css";

function getAttendanceList(data) {
  if (Array.isArray(data)) return data;
  if (Array.isArray(data?.records)) return data.records;
  if (Array.isArray(data?.attendance)) return data.attendance;
  if (Array.isArray(data?.data)) return data.data;
  if (Array.isArray(data?.data?.records)) return data.data.records;
  return [];
}

function getEmployeeName(record) {
  return (
    record.employeeName ||
    record.employee?.employeeName ||
    record.employee?.name ||
    record.name ||
    "Unknown Employee"
  );
}

function getEmployeeId(record) {
  return (
    record.employeeId ||
    record.employee?.employeeId ||
    record.employee?.id ||
    "Not available"
  );
}

function getDepartment(record) {
  return record.department || record.employee?.department || "Not available";
}

function getAttendanceStatus(record) {
  return record.status || record.attendanceStatus || "Unknown";
}

function formatTime(value) {
  if (!value) return "—";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return String(value);

  return date.toLocaleTimeString("en-IN", {
    hour: "2-digit",
    minute: "2-digit",
    hour12: true,
  });
}

function formatDate(value) {
  if (!value) return "—";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return String(value);

  return date.toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

function getDateValue(record) {
  const value =
    record.attendanceDate ||
    record.date ||
    record.checkInTime ||
    record.createdAt;

  if (!value) return "";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return String(value).slice(0, 10);
  }

  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");

  return `${year}-${month}-${day}`;
}

function AttendanceMonitoring() {
  const [records, setRecords] = useState([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [dateFilter, setDateFilter] = useState("");
  const [departmentFilter, setDepartmentFilter] = useState("All");
  const [statusFilter, setStatusFilter] = useState("All");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const fetchAttendance = async () => {
    try {
      setLoading(true);
      setError("");

      const response = await api.get("/api/hr/attendance");

      setRecords(getAttendanceList(response.data));
    } catch (err) {
      console.error("Attendance loading error:", err);

      setError(
        err.response?.data?.message ||
          "Unable to load attendance records. Please try again."
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchAttendance();
  }, []);

  const departments = useMemo(() => {
    const values = records
      .map((record) => getDepartment(record))
      .filter((value) => value !== "Not available");

    return ["All", ...new Set(values)];
  }, [records]);

  const statuses = useMemo(() => {
    const values = records
      .map((record) => getAttendanceStatus(record))
      .filter((value) => value !== "Unknown");

    return ["All", ...new Set(values)];
  }, [records]);

  const filteredRecords = useMemo(() => {
    return records.filter((record) => {
      const name = getEmployeeName(record);
      const employeeId = getEmployeeId(record);
      const department = getDepartment(record);
      const status = getAttendanceStatus(record);

      const search = searchTerm.trim().toLowerCase();

      const matchesSearch =
        name.toLowerCase().includes(search) ||
        String(employeeId).toLowerCase().includes(search);

      const matchesDate =
        !dateFilter || getDateValue(record) === dateFilter;

      const matchesDepartment =
        departmentFilter === "All" ||
        department === departmentFilter;

      const matchesStatus =
        statusFilter === "All" ||
        status.toLowerCase() === statusFilter.toLowerCase();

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

  const presentCount = filteredRecords.filter((record) =>
    ["present", "late", "on time"].includes(
      getAttendanceStatus(record).toLowerCase()
    )
  ).length;

  const absentCount = filteredRecords.filter(
    (record) =>
      getAttendanceStatus(record).toLowerCase() === "absent"
  ).length;

  const lateCount = filteredRecords.filter(
    (record) =>
      getAttendanceStatus(record).toLowerCase() === "late"
  ).length;

  const getStatusClass = (status) => {
    const value = status.toLowerCase();

    if (value === "present" || value === "on time") {
      return "attendance-status-present";
    }

    if (value === "late") {
      return "attendance-status-late";
    }

    if (value === "absent") {
      return "attendance-status-absent";
    }

    if (value.includes("leave")) {
      return "attendance-status-leave";
    }

    return "attendance-status-unknown";
  };

  const getWorkingHours = (record) => {
    if (record.workingHours) return record.workingHours;
    if (record.totalHours) return record.totalHours;

    if (!record.checkInTime || !record.checkOutTime) {
      return "—";
    }

    const start = new Date(record.checkInTime);
    const end = new Date(record.checkOutTime);

    if (
      Number.isNaN(start.getTime()) ||
      Number.isNaN(end.getTime()) ||
      end < start
    ) {
      return "—";
    }

    const minutes = Math.floor((end - start) / 60000);
    const hours = Math.floor(minutes / 60);
    const remainingMinutes = minutes % 60;

    return `${hours}h ${remainingMinutes}m`;
  };

  const clearFilters = () => {
    setSearchTerm("");
    setDateFilter("");
    setDepartmentFilter("All");
    setStatusFilter("All");
  };

  return (
    <main className="attendance-monitoring-page">
      <div className="attendance-monitoring-header">
        <div>
          <h1>Attendance Monitoring</h1>
          <p>Monitor and review employee attendance records</p>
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

      <section className="attendance-stat-grid">
        <article className="attendance-stat-card">
          <div className="attendance-stat-icon total">
            <Users size={23} />
          </div>
          <div>
            <p>Total Records</p>
            <h2>{filteredRecords.length}</h2>
          </div>
        </article>

        <article className="attendance-stat-card">
          <div className="attendance-stat-icon present">
            <CheckCircle2 size={23} />
          </div>
          <div>
            <p>Present</p>
            <h2>{presentCount}</h2>
          </div>
        </article>

        <article className="attendance-stat-card">
          <div className="attendance-stat-icon absent">
            <XCircle size={23} />
          </div>
          <div>
            <p>Absent</p>
            <h2>{absentCount}</h2>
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

      <section className="attendance-record-section">
        <div className="attendance-record-heading">
          <div>
            <h2>Attendance Records</h2>
            <p>Find attendance records using the filters below</p>
          </div>

          <span className="attendance-record-count">
            {filteredRecords.length} records
          </span>
        </div>

        <div className="attendance-filter-row">
          <div className="attendance-search-box">
            <Search size={19} />
            <input
              type="text"
              placeholder="Search employee name or ID"
              value={searchTerm}
              onChange={(event) => setSearchTerm(event.target.value)}
            />
          </div>

          <div className="attendance-date-box">
            <CalendarDays size={18} />
            <input
              type="date"
              aria-label="Filter by attendance date"
              value={dateFilter}
              onChange={(event) => setDateFilter(event.target.value)}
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
            onChange={(event) => setStatusFilter(event.target.value)}
            aria-label="Filter by attendance status"
          >
            {statuses.map((status) => (
              <option key={status} value={status}>
                {status === "All" ? "All Statuses" : status}
              </option>
            ))}
          </select>

          <button
            type="button"
            className="attendance-clear-button"
            onClick={clearFilters}
          >
            Clear
          </button>
        </div>

        {loading && (
          <div className="attendance-message">
            <RefreshCw
              size={23}
              className="attendance-loading-icon"
            />
            <p>Loading attendance records...</p>
          </div>
        )}

        {!loading && error && (
          <div className="attendance-message attendance-error">
            <AlertCircle size={24} />
            <p>{error}</p>
            <button type="button" onClick={fetchAttendance}>
              Try Again
            </button>
          </div>
        )}

        {!loading && !error && filteredRecords.length === 0 && (
          <div className="attendance-message">
            <CalendarDays size={27} />
            <p>
              {records.length === 0
                ? "No attendance records are available."
                : "No records match the selected filters."}
            </p>
          </div>
        )}

        {!loading && !error && filteredRecords.length > 0 && (
          <div className="attendance-table-wrapper">
            <table className="attendance-table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Employee ID</th>
                  <th>Department</th>
                  <th>Date</th>
                  <th>Check In</th>
                  <th>Check Out</th>
                  <th>Working Hours</th>
                  <th>Status</th>
                </tr>
              </thead>

              <tbody>
                {filteredRecords.map((record, index) => {
                  const status = getAttendanceStatus(record);

                  return (
                    <tr key={record.id || record.attendanceId || index}>
                      <td>
                        <div className="attendance-employee-cell">
                          <div className="attendance-employee-avatar">
                            {getEmployeeName(record)
                              .charAt(0)
                              .toUpperCase()}
                          </div>
                          <span>{getEmployeeName(record)}</span>
                        </div>
                      </td>

                      <td>{getEmployeeId(record)}</td>
                      <td>{getDepartment(record)}</td>
                      <td>
                        {formatDate(
                          record.attendanceDate ||
                            record.date ||
                            record.checkInTime
                        )}
                      </td>
                      <td>{formatTime(record.checkInTime)}</td>
                      <td>{formatTime(record.checkOutTime)}</td>
                      <td>{getWorkingHours(record)}</td>
                      <td>
                        <span
                          className={`attendance-status-badge ${getStatusClass(
                            status
                          )}`}
                        >
                          {status}
                        </span>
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
