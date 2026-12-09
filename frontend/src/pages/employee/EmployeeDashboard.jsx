import React, { useCallback, useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { PUNCH_TYPE, extractApiErrorMessage } from "../../services/attendanceApi";
import "../../styles/module.css";
import {
  CheckInCameraModal,
  EmployeeShell,
  createEmptyAttendance,
  formatClock,
  formatDurationMs,
  getTodayIsoDate,
  loadEmployeeWorkspace,
  readStoredEmployee,
  readTodayAttendance,
  resolveExactLocation,
  submitEmployeePunch,
  syncEmployeeAttendanceFromServer,
  writeTodayAttendance,
} from "./EmployeeAttendance";

function getAttendanceStatus(record) {
  if (record.checkOutTime) {
    return {
      label: "Day Completed",
      bg: "#eff6ff",
      color: "#1d4ed8",
      border: "#bfdbfe",
      dot: "#2563eb",
    };
  }
  if (record.lunchOutTime && !record.lunchInTime) {
    return {
      label: "On Lunch Break",
      bg: "#fffbeb",
      color: "#b45309",
      border: "#fde68a",
      dot: "#d97706",
    };
  }
  if (record.checkInTime) {
    return {
      label: "Working",
      bg: "#ecfdf5",
      color: "#065f46",
      border: "#a7f3d0",
      dot: "#059669",
    };
  }
  return {
    label: "Not Checked In",
    bg: "#f8fafc",
    color: "#475569",
    border: "#e2e8f0",
    dot: "#94a3b8",
  };
}

const cardStyle = {
  background: "#ffffff",
  border: "1px solid #e2ece6",
  borderRadius: "16px",
  padding: "22px",
  boxShadow: "0 4px 18px rgba(18, 52, 45, 0.04)",
};

function actionButtonStyle(disabled, variant = "primary") {
  const palette = {
    primary: {
      bg: "linear-gradient(135deg, #12342d 0%, #059669 100%)",
      color: "#ffffff",
      border: "1px solid #047857",
    },
    amber: {
      bg: "#fffbeb",
      color: "#92400e",
      border: "1px solid #fcd34d",
    },
    emeraldOutline: {
      bg: "#ecfdf5",
      color: "#065f46",
      border: "1px solid #6ee7b7",
    },
    slateDark: {
      bg: "#12342d",
      color: "#ffffff",
      border: "1px solid #12342d",
    },
    neutral: {
      bg: "#ffffff",
      color: "#365749",
      border: "1px solid #d5e2db",
    },
  };

  const chosen = palette[variant] || palette.primary;

  if (disabled) {
    return {
      padding: "11px 16px",
      borderRadius: "10px",
      fontSize: "0.9rem",
      fontWeight: 600,
      border: "1px solid #e2ece6",
      background: "#f3f7f5",
      color: "#8da297",
      cursor: "not-allowed",
      display: "inline-flex",
      alignItems: "center",
      justifyContent: "center",
      gap: "8px",
      transition: "all 0.15s ease",
    };
  }

  return {
    padding: "11px 16px",
    borderRadius: "10px",
    fontSize: "0.9rem",
    fontWeight: 600,
    border: chosen.border,
    background: chosen.bg,
    color: chosen.color,
    cursor: "pointer",
    display: "inline-flex",
    alignItems: "center",
    justifyContent: "center",
    gap: "8px",
    boxShadow: variant === "primary" ? "0 6px 14px rgba(5, 150, 105, 0.22)" : "none",
    transition: "all 0.15s ease",
  };
}

export default function EmployeeDashboard() {
  const [employee, setEmployee] = useState(() => readStoredEmployee());
  const [attendance, setAttendance] = useState(() =>
    readTodayAttendance(readStoredEmployee())
  );
  const [now, setNow] = useState(() => new Date());
  const [activePunchType, setActivePunchType] = useState(null);
  const [actionMessage, setActionMessage] = useState("");
  const [actionError, setActionError] = useState("");
  const [refreshingLocation, setRefreshingLocation] = useState(false);

  useEffect(() => {
    const timer = window.setInterval(() => {
      setNow(new Date());
    }, 1000);
    return () => window.clearInterval(timer);
  }, []);

  const syncFromStorage = useCallback(() => {
    const currentEmp = readStoredEmployee();
    setEmployee(currentEmp);
    setAttendance(readTodayAttendance(currentEmp));
  }, []);

  useEffect(() => {
    window.addEventListener("eams:attendance-updated", syncFromStorage);
    window.addEventListener("storage", syncFromStorage);
    return () => {
      window.removeEventListener("eams:attendance-updated", syncFromStorage);
      window.removeEventListener("storage", syncFromStorage);
    };
  }, [syncFromStorage]);

  useEffect(() => {
    let cancelled = false;
    loadEmployeeWorkspace({
      onEmployee: (merged) => {
        if (!cancelled) setEmployee(merged);
      },
      onAttendanceSynced: ({ todayEntry }) => {
        if (!cancelled) setAttendance(todayEntry);
      },
      onError: (msg) => {
        if (!cancelled) setActionError(msg);
      },
    });
    return () => {
      cancelled = true;
    };
  }, []);

  const statusInfo = useMemo(() => getAttendanceStatus(attendance), [attendance]);

  const { netWorkedMs, lunchDurationMs } = useMemo(() => {
    if (!attendance.checkInTime) {
      return { netWorkedMs: 0, lunchDurationMs: 0 };
    }
    const startMs = new Date(attendance.checkInTime).getTime();
    const endMs = attendance.checkOutTime
      ? new Date(attendance.checkOutTime).getTime()
      : now.getTime();
    const grossMs = Math.max(0, endMs - startMs);

    let lunchMs = 0;
    if (attendance.lunchOutTime) {
      const lunchStartMs = new Date(attendance.lunchOutTime).getTime();
      const lunchEndMs = attendance.lunchInTime
        ? new Date(attendance.lunchInTime).getTime()
        : endMs;
      lunchMs = Math.max(0, lunchEndMs - lunchStartMs);
    }

    return {
      netWorkedMs: Math.max(0, grossMs - lunchMs),
      lunchDurationMs: lunchMs,
    };
  }, [attendance, now]);

  const openPunchModal = (punchType) => {
    setActionError("");
    setActionMessage("");
    setActivePunchType(punchType);
  };

  const handleOpenCheckIn = () => {
    if (attendance.checkInTime) {
      setActionError("You have already checked in today.");
      return;
    }
    openPunchModal(PUNCH_TYPE.MORNING);
  };

  const handleLunchOut = () => {
    if (!attendance.checkInTime || attendance.lunchOutTime || attendance.checkOutTime) {
      return;
    }
    openPunchModal(PUNCH_TYPE.LUNCH);
  };

  const handleLunchIn = () => {
    if (!attendance.lunchOutTime || attendance.lunchInTime || attendance.checkOutTime) {
      return;
    }
    openPunchModal(PUNCH_TYPE.LUNCH_END);
  };

  const handleCheckOut = () => {
    if (
      !attendance.checkInTime ||
      attendance.checkOutTime ||
      (attendance.lunchOutTime && !attendance.lunchInTime)
    ) {
      return;
    }
    openPunchModal(PUNCH_TYPE.EVENING);
  };

  const handlePunchVerified = async (payload) => {
    const result = await submitEmployeePunch({
      employee,
      ...payload,
    });
    setAttendance(result.attendance);
    setActivePunchType(null);
    setActionError(result.locationError || "");
    setActionMessage(result.message);
  };

  const handleResetToday = async () => {
    setActionError("");
    const token = localStorage.getItem("eams_access_token");
    if (token) {
      try {
        const synced = await syncEmployeeAttendanceFromServer(employee);
        setAttendance(synced.todayEntry);
        setActionMessage(
          synced.todayEntry.checkInTime
            ? "Synced today's attendance from server (submitted server punches cannot be deleted)."
            : "No attendance punches recorded on server for today."
        );
      } catch (err) {
        setActionError(extractApiErrorMessage(err));
      }
      return;
    }

    const fresh = createEmptyAttendance(getTodayIsoDate());
    writeTodayAttendance(fresh, employee);
    setAttendance(fresh);
    setActionMessage(
      "Today's attendance cleared. Click Check In to verify with live camera and exact GPS location."
    );
  };

  const handleRefreshLocation = async () => {
    setRefreshingLocation(true);
    setActionError("");
    try {
      const freshLocation = await resolveExactLocation();
      const updated = {
        ...attendance,
        checkInLocation: freshLocation,
      };
      writeTodayAttendance(updated, employee);
      setAttendance(updated);
      setActionMessage("Exact GPS location refreshed.");
    } catch (err) {
      setActionError(err.message || "Unable to fetch exact GPS coordinates.");
    } finally {
      setRefreshingLocation(false);
    }
  };

  const canCheckIn = !attendance.checkInTime;
  const canLunchOut =
    Boolean(attendance.checkInTime) &&
    !attendance.lunchOutTime &&
    !attendance.checkOutTime;
  const canLunchIn =
    Boolean(attendance.lunchOutTime) &&
    !attendance.lunchInTime &&
    !attendance.checkOutTime;
  const canCheckOut =
    Boolean(attendance.checkInTime) &&
    !attendance.checkOutTime &&
    !(attendance.lunchOutTime && !attendance.lunchInTime);

  const location = attendance.checkInLocation;
  const mapsUrl =
    location && typeof location.latitude === "number" && typeof location.longitude === "number"
      ? `https://www.google.com/maps?q=${location.latitude},${location.longitude}`
      : null;

  return (
    <EmployeeShell
      employee={employee}
      subtitle={`${employee.employeeName} • Attendance & Shift Tracker`}
    >
      <div
        style={{
          display: "flex",
          flexWrap: "wrap",
          justifyContent: "space-between",
          alignItems: "flex-end",
          gap: "16px",
          marginBottom: "24px",
        }}
      >
        <div className="eams-page-title" style={{ marginBottom: 0 }}>
          <div>
            <p className="eams-eyebrow">Employee Attendance Workspace</p>
            <h1>Welcome, {employee.employeeName}</h1>
            <p style={{ margin: "6px 0 0", color: "#5b7167", fontSize: "0.95rem" }}>
              {now.toLocaleDateString([], {
                weekday: "long",
                year: "numeric",
                month: "long",
                day: "numeric",
              })}{" "}
              • Live Clock:{" "}
              <strong style={{ color: "#065f46", fontVariantNumeric: "tabular-nums" }}>
                {formatClock(now, true)}
              </strong>
            </p>
          </div>
        </div>

        <div style={{ display: "flex", alignItems: "center", gap: "10px", flexWrap: "wrap" }}>
          <span
            style={{
              display: "inline-flex",
              alignItems: "center",
              gap: "8px",
              padding: "8px 14px",
              borderRadius: "999px",
              background: statusInfo.bg,
              color: statusInfo.color,
              border: `1px solid ${statusInfo.border}`,
              fontSize: "0.875rem",
              fontWeight: 700,
            }}
          >
            <span
              style={{
                width: "8px",
                height: "8px",
                borderRadius: "999px",
                background: statusInfo.dot,
              }}
            />
            {statusInfo.label}
          </span>

          <Link
            to="/employee/attendance"
            style={{
              padding: "9px 15px",
              borderRadius: "10px",
              background: "#ffffff",
              border: "1px solid #d5e2db",
              color: "#12342d",
              fontWeight: 700,
              fontSize: "0.875rem",
              textDecoration: "none",
            }}
          >
            View Attendance Log
          </Link>
        </div>
      </div>

      {actionMessage && (
        <div
          style={{
            marginBottom: "16px",
            padding: "12px 16px",
            borderRadius: "12px",
            background: "#ecfdf5",
            border: "1px solid #a7f3d0",
            color: "#065f46",
            fontSize: "0.9rem",
            fontWeight: 600,
          }}
        >
          {actionMessage}
        </div>
      )}

      {actionError && (
        <div
          style={{
            marginBottom: "16px",
            padding: "12px 16px",
            borderRadius: "12px",
            background: "#fef2f2",
            border: "1px solid #fecaca",
            color: "#991b1b",
            fontSize: "0.9rem",
            fontWeight: 600,
          }}
        >
          {actionError}
        </div>
      )}

      <div
        style={{
          display: "grid",
          gridTemplateColumns: "repeat(auto-fit, minmax(320px, 1fr))",
          gap: "20px",
          marginBottom: "20px",
        }}
      >
        <section style={cardStyle}>
          <div
            style={{
              display: "flex",
              alignItems: "center",
              justifyContent: "space-between",
              gap: "12px",
              marginBottom: "18px",
            }}
          >
            <div style={{ display: "flex", alignItems: "center", gap: "14px" }}>
              <div
                style={{
                  width: "52px",
                  height: "52px",
                  borderRadius: "14px",
                  background: "linear-gradient(135deg, #064e3b 0%, #059669 100%)",
                  color: "#ffffff",
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "center",
                  fontWeight: 800,
                  fontSize: "1.1rem",
                  letterSpacing: "0.02em",
                }}
              >
                {employee.employeeName
                  .split(" ")
                  .filter(Boolean)
                  .slice(0, 2)
                  .map((part) => part[0].toUpperCase())
                  .join("")}
              </div>
              <div>
                <h2 style={{ margin: 0, fontSize: "1.1rem", color: "#12342d" }}>
                  My Details
                </h2>
                <p style={{ margin: "2px 0 0", fontSize: "0.85rem", color: "#5b7167" }}>
                  {employee.department}
                </p>
              </div>
            </div>

            <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
              <span
                style={{
                  padding: "5px 10px",
                  borderRadius: "8px",
                  background: "#ecfdf5",
                  color: "#065f46",
                  fontWeight: 700,
                  fontSize: "0.8rem",
                }}
              >
                {employee.employeeId}
              </span>
              <Link
                to="/employee/profile"
                style={{
                  padding: "5px 10px",
                  borderRadius: "8px",
                  background: "#ffffff",
                  border: "1px solid #d5e2db",
                  color: "#12342d",
                  fontWeight: 700,
                  fontSize: "0.78rem",
                  textDecoration: "none",
                }}
              >
                Full Profile →
              </Link>
            </div>
          </div>

          <div
            style={{
              display: "grid",
              gridTemplateColumns: "repeat(auto-fit, minmax(180px, 1fr))",
              gap: "12px",
            }}
          >
            {[
              { label: "Full Name", value: employee.employeeName },
              { label: "Employee ID", value: employee.employeeId },
              { label: "Department", value: employee.department },
              { label: "Email Address", value: employee.email },
              { label: "Phone Number", value: employee.phoneNumber },
            ].map((item) => (
              <div
                key={item.label}
                style={{
                  padding: "11px 13px",
                  borderRadius: "10px",
                  background: "#f8fbf9",
                  border: "1px solid #e2ece6",
                }}
              >
                <div
                  style={{
                    fontSize: "0.73rem",
                    textTransform: "uppercase",
                    letterSpacing: "0.04em",
                    color: "#5b7167",
                    fontWeight: 700,
                    marginBottom: "4px",
                  }}
                >
                  {item.label}
                </div>
                <div
                  style={{
                    fontSize: "0.9rem",
                    color: "#12342d",
                    fontWeight: 600,
                    wordBreak: "break-word",
                  }}
                >
                  {item.value}
                </div>
              </div>
            ))}
          </div>
        </section>

        <section style={cardStyle}>
          <div
            style={{
              display: "flex",
              justifyContent: "space-between",
              alignItems: "flex-start",
              gap: "12px",
              marginBottom: "16px",
            }}
          >
            <div>
              <h2 style={{ margin: 0, fontSize: "1.1rem", color: "#12342d" }}>
                Attendance &amp; Login / Logout Times
              </h2>
              <p style={{ margin: "4px 0 0", fontSize: "0.85rem", color: "#5b7167" }}>
                Click any punch button to verify with live camera (1 person only) and record your
                GPS location to the server.
              </p>
            </div>
          </div>

          <div
            style={{
              display: "grid",
              gridTemplateColumns: "repeat(2, minmax(0, 1fr))",
              gap: "10px",
              marginBottom: "16px",
            }}
          >
            <button
              type="button"
              onClick={handleOpenCheckIn}
              disabled={!canCheckIn}
              style={actionButtonStyle(!canCheckIn, "primary")}
            >
              <span>Check In (Live Cam + GPS)</span>
            </button>

            <button
              type="button"
              onClick={handleLunchOut}
              disabled={!canLunchOut}
              style={actionButtonStyle(!canLunchOut, "amber")}
            >
              <span>Lunch Out</span>
            </button>

            <button
              type="button"
              onClick={handleLunchIn}
              disabled={!canLunchIn}
              style={actionButtonStyle(!canLunchIn, "emeraldOutline")}
            >
              <span>Lunch In</span>
            </button>

            <button
              type="button"
              onClick={handleCheckOut}
              disabled={!canCheckOut}
              style={actionButtonStyle(!canCheckOut, "slateDark")}
            >
              <span>Check Out</span>
            </button>
          </div>

          <div
            style={{
              display: "grid",
              gridTemplateColumns: "repeat(auto-fit, minmax(115px, 1fr))",
              gap: "10px",
              marginBottom: "14px",
            }}
          >
            {[
              { label: "Logged In (Check-In)", value: formatClock(attendance.checkInTime) },
              { label: "Lunch Out", value: formatClock(attendance.lunchOutTime) },
              { label: "Lunch In", value: formatClock(attendance.lunchInTime) },
              { label: "Logged Out (Check-Out)", value: formatClock(attendance.checkOutTime) },
              { label: "Lunch Break", value: formatDurationMs(lunchDurationMs) },
              { label: "Net Worked", value: formatDurationMs(netWorkedMs) },
            ].map((slot) => (
              <div
                key={slot.label}
                style={{
                  padding: "10px 12px",
                  borderRadius: "10px",
                  background: "#f8fbf9",
                  border: "1px solid #e2ece6",
                }}
              >
                <div style={{ fontSize: "0.75rem", color: "#5b7167", fontWeight: 600 }}>
                  {slot.label}
                </div>
                <div
                  style={{
                    marginTop: "3px",
                    fontSize: "0.95rem",
                    fontWeight: 700,
                    color: "#12342d",
                    fontVariantNumeric: "tabular-nums",
                  }}
                >
                  {slot.value}
                </div>
              </div>
            ))}
          </div>

          <div
            style={{
              display: "flex",
              justifyContent: "space-between",
              alignItems: "center",
              gap: "12px",
              flexWrap: "wrap",
            }}
          >
            <span style={{ fontSize: "0.8rem", color: "#5b7167" }}>
              Shift Standard: 09:00 AM – 06:00 PM
            </span>
            <button
              type="button"
              onClick={handleResetToday}
              style={{
                ...actionButtonStyle(false, "neutral"),
                padding: "7px 12px",
                fontSize: "0.8rem",
              }}
            >
              Reset Today
            </button>
          </div>
        </section>
      </div>

      <section style={cardStyle}>
        <div
          style={{
            display: "flex",
            justifyContent: "space-between",
            alignItems: "center",
            gap: "12px",
            marginBottom: "14px",
            flexWrap: "wrap",
          }}
        >
          <div>
            <h2 style={{ margin: 0, fontSize: "1.05rem", color: "#12342d" }}>
              Live Verification &amp; Exact Check-In Location
            </h2>
            <p style={{ margin: "3px 0 0", fontSize: "0.82rem", color: "#5b7167" }}>
              Live webcam 1-person check (no snapshots saved) with high-accuracy GPS coordinates
            </p>
          </div>

          <div style={{ display: "flex", alignItems: "center", gap: "8px", flexWrap: "wrap" }}>
            {attendance.cameraVerified && (
              <span
                style={{
                  padding: "5px 10px",
                  borderRadius: "999px",
                  background: "#ecfdf5",
                  border: "1px solid #6ee7b7",
                  color: "#065f46",
                  fontSize: "0.78rem",
                  fontWeight: 700,
                }}
              >
                Live Cam Verified (1 Person)
              </span>
            )}
            {attendance.checkInTime && (
              <button
                type="button"
                onClick={handleRefreshLocation}
                disabled={refreshingLocation}
                style={{
                  ...actionButtonStyle(refreshingLocation, "emeraldOutline"),
                  padding: "7px 12px",
                  fontSize: "0.8rem",
                }}
              >
                {refreshingLocation ? "Locating..." : "Refresh Location"}
              </button>
            )}
          </div>
        </div>

        {location ? (
          <div style={{ display: "grid", gap: "10px" }}>
            <div
              style={{
                padding: "12px 14px",
                borderRadius: "10px",
                background: "#ecfdf5",
                border: "1px solid #a7f3d0",
                color: "#064e3b",
                fontSize: "0.88rem",
                lineHeight: 1.45,
                fontWeight: 600,
              }}
            >
              {location.address ||
                `${location.latitude.toFixed(6)}, ${location.longitude.toFixed(6)}`}
            </div>

            <div
              style={{
                display: "grid",
                gridTemplateColumns: "repeat(auto-fit, minmax(150px, 1fr))",
                gap: "10px",
              }}
            >
              <div
                style={{
                  padding: "10px 12px",
                  borderRadius: "10px",
                  background: "#f8fbf9",
                  border: "1px solid #e2ece6",
                }}
              >
                <div style={{ fontSize: "0.73rem", color: "#5b7167", fontWeight: 700 }}>
                  Latitude
                </div>
                <div
                  style={{
                    fontSize: "0.9rem",
                    fontWeight: 700,
                    color: "#12342d",
                    fontVariantNumeric: "tabular-nums",
                  }}
                >
                  {location.latitude.toFixed(6)}
                </div>
              </div>

              <div
                style={{
                  padding: "10px 12px",
                  borderRadius: "10px",
                  background: "#f8fbf9",
                  border: "1px solid #e2ece6",
                }}
              >
                <div style={{ fontSize: "0.73rem", color: "#5b7167", fontWeight: 700 }}>
                  Longitude
                </div>
                <div
                  style={{
                    fontSize: "0.9rem",
                    fontWeight: 700,
                    color: "#12342d",
                    fontVariantNumeric: "tabular-nums",
                  }}
                >
                  {location.longitude.toFixed(6)}
                </div>
              </div>

              <div
                style={{
                  padding: "10px 12px",
                  borderRadius: "10px",
                  background: "#f8fbf9",
                  border: "1px solid #e2ece6",
                }}
              >
                <div style={{ fontSize: "0.73rem", color: "#5b7167", fontWeight: 700 }}>
                  GPS Accuracy
                </div>
                <div
                  style={{
                    fontSize: "0.9rem",
                    fontWeight: 700,
                    color: "#12342d",
                  }}
                >
                  {typeof location.accuracy === "number"
                    ? `±${Math.round(location.accuracy)} m`
                    : "N/A"}
                </div>
              </div>

              <div
                style={{
                  padding: "10px 12px",
                  borderRadius: "10px",
                  background: "#f8fbf9",
                  border: "1px solid #e2ece6",
                }}
              >
                <div style={{ fontSize: "0.73rem", color: "#5b7167", fontWeight: 700 }}>
                  Live Cam Check
                </div>
                <div style={{ fontSize: "0.9rem", fontWeight: 700, color: "#065f46" }}>
                  {attendance.cameraVerified
                    ? `1 Person @ ${formatClock(attendance.verifiedAt || attendance.checkInTime)}`
                    : "Pending"}
                </div>
              </div>
            </div>

            <div
              style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                gap: "12px",
                flexWrap: "wrap",
                marginTop: "2px",
              }}
            >
              <span style={{ fontSize: "0.8rem", color: "#5b7167" }}>
                Location Captured: {formatClock(location.capturedAt)}
              </span>
              {mapsUrl && (
                <a
                  href={mapsUrl}
                  target="_blank"
                  rel="noreferrer"
                  style={{
                    color: "#059669",
                    fontWeight: 700,
                    fontSize: "0.85rem",
                    textDecoration: "none",
                  }}
                >
                  Open Exact Location in Maps →
                </a>
              )}
            </div>
          </div>
        ) : (
          <div
            style={{
              borderRadius: "12px",
              border: "1px dashed #cbd9d1",
              background: "#f8fbf9",
              padding: "24px 18px",
              textAlign: "center",
              color: "#5b7167",
              fontSize: "0.9rem",
            }}
          >
            {attendance.checkInTime
              ? "Live camera verification completed (1 person). Click Refresh Location to detect GPS coordinates."
              : "Click Check In above to complete live camera verification (1 person only) and record your exact GPS location."}
          </div>
        )}
      </section>

      <CheckInCameraModal
        isOpen={Boolean(activePunchType)}
        punchType={activePunchType || PUNCH_TYPE.MORNING}
        onClose={() => setActivePunchType(null)}
        onVerified={handlePunchVerified}
      />
    </EmployeeShell>
  );
}
