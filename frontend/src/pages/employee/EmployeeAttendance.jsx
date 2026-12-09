import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { NavLink, useNavigate } from "react-router-dom";
import { FaceDetector, FilesetResolver } from "@mediapipe/tasks-vision";
import {
  CalendarCheck2,
  Camera,
  CheckCircle2,
  Coffee,
  ExternalLink,
  LayoutDashboard,
  LogIn,
  LogOut,
  MapPin,
  RefreshCw,
  RotateCcw,
  ShieldAlert,
  ShieldCheck,
  UserCircle2,
  Users,
  Video,
  X,
  XCircle,
} from "lucide-react";
import api from "../../services/api";
import {
  PUNCH_META,
  PUNCH_TYPE,
  extractApiErrorMessage,
  fetchEmployeePunchHistory,
  formatPunchSuccessMessage,
  groupPunchesByDate,
  recordAttendancePunch,
} from "../../services/attendanceApi";
import { upsertEmployeeAttendanceLedger } from "../../services/attendanceLedger";
import { logout as clearAuthSession } from "../../services/authService";
import "../../styles/module.css";

export const EMPLOYEE_NAV_LINKS = [
  { label: "Dashboard", to: "/employee/dashboard", icon: LayoutDashboard },
  { label: "My Attendance", to: "/employee/attendance", icon: CalendarCheck2 },
  { label: "My Profile", to: "/employee/profile", icon: UserCircle2 },
];

const LEGACY_ATTENDANCE_KEY = "eams_employee_attendance_today";

let faceDetectorPromise = null;

async function getFaceDetector() {
  if (!faceDetectorPromise) {
    faceDetectorPromise = (async () => {
      const vision = await FilesetResolver.forVisionTasks("/mediapipe/wasm");
      return FaceDetector.createFromOptions(vision, {
        baseOptions: {
          modelAssetPath: "/mediapipe/blaze_face_short_range.tflite",
        },
        runningMode: "IMAGE",
        minDetectionConfidence: 0.55,
        minSuppressionThreshold: 0.3,
      });
    })().catch((err) => {
      faceDetectorPromise = null;
      throw err;
    });
  }
  return faceDetectorPromise;
}

export function getTodayIsoDate() {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function readStoredEmployee() {
  const emptyGuest = {
    employeeId: "GUEST",
    employeeName: "Employee",
    email: "Not signed in",
    phoneNumber: "—",
    department: "—",
    designation: "Employee",
  };

  try {
    const raw = localStorage.getItem("eams_user");
    if (!raw) return emptyGuest;
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") return emptyGuest;
    return {
      employeeId: parsed.employeeId || parsed.employeeCode || "—",
      employeeName: parsed.employeeName || parsed.name || "Employee",
      email: parsed.email || "—",
      phoneNumber: parsed.phoneNumber || parsed.phone || "—",
      department: parsed.department || "—",
      designation: parsed.designation || "Employee",
      workLocation: parsed.workLocation || "",
      shiftTiming: parsed.shiftTiming || "09:00 AM – 06:00 PM",
      joinedDate: parsed.joinedDate || "",
      bio: parsed.bio || "",
      avatarUrl: parsed.avatarUrl || "",
    };
  } catch {
    return emptyGuest;
  }
}

export function getEmployeeStorageKey(employee) {
  const emp = employee || readStoredEmployee();
  const identifier = emp?.employeeId && emp.employeeId !== "—"
    ? emp.employeeId
    : emp?.email && emp.email !== "—"
      ? emp.email
      : "guest";
  return String(identifier).trim().toLowerCase().replace(/[^a-z0-9_-]/g, "_");
}

function getTodayStorageKey(employee, date = getTodayIsoDate()) {
  return `eams_attendance_${date}_${getEmployeeStorageKey(employee)}`;
}

function getHistoryStorageKey(employee) {
  return `eams_attendance_history_${getEmployeeStorageKey(employee)}`;
}

export function createEmptyAttendance(date = getTodayIsoDate()) {
  return {
    date,
    checkInTime: null,
    lunchOutTime: null,
    lunchInTime: null,
    checkOutTime: null,
    cameraVerified: false,
    verifiedPeopleCount: 0,
    verifiedAt: null,
    checkInLocation: null,
    serverPunches: null,
  };
}

export function readTodayAttendance(employee) {
  const today = getTodayIsoDate();
  const emptyState = createEmptyAttendance(today);

  try {
    // Purge legacy shared key if present so previous employees' logs never leak
    localStorage.removeItem(LEGACY_ATTENDANCE_KEY);
    const key = getTodayStorageKey(employee, today);
    const raw = localStorage.getItem(key);
    if (!raw) return emptyState;
    const parsed = JSON.parse(raw);
    if (!parsed || parsed.date !== today) return emptyState;
    return {
      ...emptyState,
      ...parsed,
    };
  } catch {
    return emptyState;
  }
}

export function readEmployeeAttendanceHistory(employee) {
  try {
    const raw = localStorage.getItem(getHistoryStorageKey(employee));
    const parsed = raw ? JSON.parse(raw) : [];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function writeTodayAttendance(nextState, employee) {
  const emp = employee || readStoredEmployee();
  const today = nextState?.date || getTodayIsoDate();
  const sanitized = {
    date: today,
    checkInTime: nextState.checkInTime || null,
    lunchOutTime: nextState.lunchOutTime || null,
    lunchInTime: nextState.lunchInTime || null,
    checkOutTime: nextState.checkOutTime || null,
    cameraVerified: Boolean(nextState.cameraVerified),
    verifiedPeopleCount: Number(nextState.verifiedPeopleCount || 0),
    verifiedAt: nextState.verifiedAt || null,
    checkInLocation: nextState.checkInLocation || null,
    serverPunches: nextState.serverPunches || null,
  };

  try {
    localStorage.setItem(getTodayStorageKey(emp, today), JSON.stringify(sanitized));

    // Keep only this specific employee's own attendance history
    const history = readEmployeeAttendanceHistory(emp).filter((item) => item.date !== today);
    if (sanitized.checkInTime) {
      history.unshift(sanitized);
    }
    localStorage.setItem(
      getHistoryStorageKey(emp),
      JSON.stringify(history.slice(0, 60))
    );
  } catch {
    // Ignore storage quota errors
  }

  upsertEmployeeAttendanceLedger(sanitized, emp);
  window.dispatchEvent(new Event("eams:attendance-updated"));
}

export function writeEmployeeAttendanceHistory(historyEntries, employee) {
  const emp = employee || readStoredEmployee();
  const today = getTodayIsoDate();
  const sanitizedList = (Array.isArray(historyEntries) ? historyEntries : []).map((entry) => ({
    date: entry.date,
    checkInTime: entry.checkInTime || null,
    lunchOutTime: entry.lunchOutTime || null,
    lunchInTime: entry.lunchInTime || null,
    checkOutTime: entry.checkOutTime || null,
    cameraVerified: Boolean(entry.cameraVerified),
    verifiedPeopleCount: Number(entry.verifiedPeopleCount || (entry.checkInTime ? 1 : 0)),
    verifiedAt: entry.verifiedAt || entry.checkInTime || null,
    checkInLocation: entry.checkInLocation || null,
    serverPunches: entry.serverPunches || null,
  }));

  const todayEntry =
    sanitizedList.find((item) => item.date === today) || createEmptyAttendance(today);

  try {
    localStorage.setItem(getTodayStorageKey(emp, today), JSON.stringify(todayEntry));
    localStorage.setItem(
      getHistoryStorageKey(emp),
      JSON.stringify(sanitizedList.slice(0, 60))
    );
  } catch {
    // Ignore storage quota errors
  }

  upsertEmployeeAttendanceLedger(todayEntry, emp);
  window.dispatchEvent(new Event("eams:attendance-updated"));
  return { todayEntry, historyRows: sanitizedList };
}

export async function syncEmployeeAttendanceFromServer(employee) {
  const emp = employee || readStoredEmployee();
  const token = localStorage.getItem("eams_access_token");
  if (!token) {
    return {
      todayEntry: readTodayAttendance(emp),
      historyRows: readEmployeeAttendanceHistory(emp),
    };
  }

  const punches = await fetchEmployeePunchHistory();
  const existingHistory = readEmployeeAttendanceHistory(emp);
  const grouped = groupPunchesByDate(punches, existingHistory);
  return writeEmployeeAttendanceHistory(grouped, emp);
}

export async function loadEmployeeWorkspace({ onEmployee, onAttendanceSynced, onError }) {
  const token = localStorage.getItem("eams_access_token");
  if (!token) return;

  let activeEmp = readStoredEmployee();
  try {
    const { data } = await api.get("/api/employees/profile");
    if (data?.employee) {
      activeEmp = { ...activeEmp, ...data.employee };
      localStorage.setItem("eams_user", JSON.stringify(activeEmp));
      onEmployee?.(activeEmp);
    }
  } catch (err) {
    if (err?.response?.status === 401) {
      onError?.(extractApiErrorMessage(err));
      return;
    }
  }

  try {
    const synced = await syncEmployeeAttendanceFromServer(activeEmp);
    onAttendanceSynced?.(synced);
  } catch (err) {
    onError?.(extractApiErrorMessage(err, "Unable to sync attendance records from server."));
  }
}

export async function submitEmployeePunch({
  employee,
  punchType = PUNCH_TYPE.MORNING,
  cameraVerified,
  personCount,
  verifiedAt,
  location,
  locationError,
  photoBlob,
}) {
  const emp = employee || readStoredEmployee();
  const meta = PUNCH_META[punchType] || PUNCH_META[PUNCH_TYPE.MORNING];
  const token = localStorage.getItem("eams_access_token");
  const currentToday = readTodayAttendance(emp);

  if (token) {
    if (
      !location ||
      typeof location.latitude !== "number" ||
      typeof location.longitude !== "number"
    ) {
      throw new Error(
        locationError ||
          "Exact GPS location is required by the server. Please allow location access and retry."
      );
    }

    let response;
    try {
      response = await recordAttendancePunch({
        punchType,
        latitude: location.latitude,
        longitude: location.longitude,
        photoBlob,
      });
    } catch (err) {
      if (err?.response?.status === 409) {
        try {
          await syncEmployeeAttendanceFromServer(emp);
        } catch {
          // Best-effort refresh on duplicate punch
        }
      }
      throw new Error(extractApiErrorMessage(err));
    }

    const recordedIso = response?.punchedAt || new Date().toISOString();
    const punchDate = response?.attendanceDate || getTodayIsoDate();
    const baseState =
      currentToday.date === punchDate ? currentToday : createEmptyAttendance(punchDate);

    const nextState = {
      ...baseState,
      date: punchDate,
      [meta.stateField]: recordedIso,
      cameraVerified: Boolean(cameraVerified),
      verifiedPeopleCount: Number(personCount || 1),
      verifiedAt:
        punchType === PUNCH_TYPE.MORNING
          ? recordedIso
          : baseState.verifiedAt || verifiedAt || recordedIso,
      checkInLocation:
        punchType === PUNCH_TYPE.MORNING || !baseState.checkInLocation
          ? location
          : baseState.checkInLocation,
      serverPunches: {
        ...(baseState.serverPunches || {}),
        [punchType]: {
          id: response?.id,
          timingStatus: response?.timingStatus,
          minutesEarlyOrLate: response?.minutesEarlyOrLate,
          scheduledTime: response?.scheduledTime,
        },
      },
    };

    writeTodayAttendance(nextState, emp);
    try {
      const synced = await syncEmployeeAttendanceFromServer(emp);
      return {
        attendance: synced.todayEntry,
        historyRows: synced.historyRows,
        message: formatPunchSuccessMessage(
          punchType,
          response,
          formatClock(recordedIso),
          location
        ),
      };
    } catch {
      return {
        attendance: nextState,
        historyRows: readEmployeeAttendanceHistory(emp),
        message: formatPunchSuccessMessage(
          punchType,
          response,
          formatClock(recordedIso),
          location
        ),
      };
    }
  }

  const nowIso = new Date().toISOString();
  const nextState = {
    ...currentToday,
    date: getTodayIsoDate(),
    [meta.stateField]: nowIso,
    cameraVerified: Boolean(cameraVerified),
    verifiedPeopleCount: Number(personCount || 1),
    verifiedAt:
      punchType === PUNCH_TYPE.MORNING
        ? verifiedAt || nowIso
        : currentToday.verifiedAt || verifiedAt || nowIso,
    checkInLocation: location || currentToday.checkInLocation || null,
  };
  writeTodayAttendance(nextState, emp);
  return {
    attendance: nextState,
    historyRows: readEmployeeAttendanceHistory(emp),
    locationError,
    message: `${meta.title} marked locally at ${formatClock(nowIso)} (sign in with JWT to persist to server).`,
  };
}

export function formatClock(isoOrDate, includeSeconds = false) {
  if (!isoOrDate) return "--:--";
  const dateObj = isoOrDate instanceof Date ? isoOrDate : new Date(isoOrDate);
  if (Number.isNaN(dateObj.getTime())) return "--:--";
  return dateObj.toLocaleTimeString("en-US", {
    hour: "2-digit",
    minute: "2-digit",
    ...(includeSeconds ? { second: "2-digit" } : {}),
    hour12: true,
  });
}

export function formatDurationMs(ms) {
  if (!ms || ms <= 0) return "0h 00m";
  const totalMinutes = Math.floor(ms / 60000);
  const hours = Math.floor(totalMinutes / 60);
  const mins = totalMinutes % 60;
  return `${hours}h ${String(mins).padStart(2, "0")}m`;
}

export async function resolveExactLocation() {
  if (!("geolocation" in navigator)) {
    throw new Error("Geolocation is not supported by this browser.");
  }

  const position = await new Promise((resolve, reject) => {
    navigator.geolocation.getCurrentPosition(resolve, reject, {
      enableHighAccuracy: true,
      timeout: 10000,
      maximumAge: 0,
    });
  });

  const { latitude, longitude, accuracy } = position.coords;
  const latFixed = Number(latitude.toFixed(6));
  const lngFixed = Number(longitude.toFixed(6));
  let address = `Lat ${latFixed}, Lng ${lngFixed}`;

  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 4500);
    const res = await fetch(
      `https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${latFixed}&lon=${lngFixed}`,
      { signal: controller.signal }
    );
    clearTimeout(timer);
    if (res.ok) {
      const geo = await res.json();
      if (geo?.display_name) {
        address = geo.display_name;
      }
    }
  } catch {
    // Keep exact GPS coordinates if reverse geocoding is unreachable
  }

  return {
    latitude: latFixed,
    longitude: lngFixed,
    accuracy: Math.round(accuracy),
    address,
    capturedAt: new Date().toISOString(),
  };
}

function drawDetectionBoxes(canvas, width, height, detections) {
  if (!canvas) return;
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext("2d");
  if (!ctx) return;
  ctx.clearRect(0, 0, width, height);

  if (!detections || detections.length === 0) return;

  const isValidSingle = detections.length === 1;
  const strokeColor = isValidSingle ? "#22c55e" : "#ef4444";

  detections.forEach((det, idx) => {
    const box = det.boundingBox;
    if (!box) return;
    ctx.strokeStyle = strokeColor;
    ctx.lineWidth = 3;
    ctx.strokeRect(box.originX, box.originY, box.width, box.height);

    const tag = isValidSingle
      ? "Live Cam: 1 Person Verified"
      : `Person ${idx + 1} (Only 1 Allowed)`;
    ctx.font = "bold 13px sans-serif";
    const textWidth = ctx.measureText(tag).width;
    const labelY = Math.max(22, box.originY - 6);
    ctx.fillStyle = strokeColor;
    ctx.fillRect(box.originX, labelY - 18, textWidth + 14, 22);
    ctx.fillStyle = "#ffffff";
    ctx.fillText(tag, box.originX + 7, labelY - 3);
  });
}

export function CheckInCameraModal({
  isOpen,
  onClose,
  onVerified,
  punchType = PUNCH_TYPE.MORNING,
}) {
  const meta = PUNCH_META[punchType] || PUNCH_META[PUNCH_TYPE.MORNING];
  const videoRef = useRef(null);
  const overlayRef = useRef(null);
  const analysisCanvasRef = useRef(null);
  const streamRef = useRef(null);

  const [detectorReady, setDetectorReady] = useState(false);
  const [detectorError, setDetectorError] = useState("");
  const [cameraReady, setCameraReady] = useState(false);
  const [cameraError, setCameraError] = useState("");
  const [personCount, setPersonCount] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [modalMessage, setModalMessage] = useState("");

  const stopCamera = useCallback(() => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((track) => track.stop());
      streamRef.current = null;
    }
    setCameraReady(false);
  }, []);

  const startLiveCamera = useCallback(async () => {
    setCameraError("");
    setPersonCount(0);

    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraError("Live webcam API is unavailable in this browser.");
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: "user", width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false,
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
      }
      setCameraReady(true);
    } catch {
      setCameraError(
        "Camera permission denied or no webcam found. Please allow camera access and click Retry Camera."
      );
    }
  }, []);

  useEffect(() => {
    if (!isOpen) {
      stopCamera();
      return undefined;
    }

    let cancelled = false;
    setModalMessage("");
    setDetectorError("");
    setPersonCount(0);

    getFaceDetector()
      .then(() => {
        if (!cancelled) setDetectorReady(true);
      })
      .catch(() => {
        if (!cancelled) {
          setDetectorError("Unable to load live person detector. Refresh and retry.");
        }
      });

    startLiveCamera();

    return () => {
      cancelled = true;
      stopCamera();
    };
  }, [isOpen, startLiveCamera, stopCamera]);

  useEffect(() => {
    if (!isOpen || !cameraReady || !detectorReady) return undefined;

    let running = false;
    const interval = setInterval(async () => {
      if (running || !videoRef.current || videoRef.current.readyState < 2) return;
      const video = videoRef.current;
      if (!video.videoWidth || !video.videoHeight) return;

      running = true;
      try {
        const detector = await getFaceDetector();
        if (!analysisCanvasRef.current) {
          analysisCanvasRef.current = document.createElement("canvas");
        }
        const canvas = analysisCanvasRef.current;
        canvas.width = video.videoWidth;
        canvas.height = video.videoHeight;
        const ctx = canvas.getContext("2d");
        if (ctx) {
          ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
          const result = detector.detect(canvas);
          const detections = result?.detections || [];
          setPersonCount(detections.length);
          drawDetectionBoxes(overlayRef.current, canvas.width, canvas.height, detections);
        }
      } catch {
        // Ignore transient frame read errors
      } finally {
        running = false;
      }
    }, 200);

    return () => clearInterval(interval);
  }, [isOpen, cameraReady, detectorReady]);

  const handleConfirmLiveCheckIn = async () => {
    setModalMessage("");
    setSubmitting(true);

    try {
      const detector = await getFaceDetector();
      if (!videoRef.current || videoRef.current.readyState < 2) {
        setModalMessage("Live camera feed is not ready yet.");
        setSubmitting(false);
        return;
      }

      const video = videoRef.current;
      const frameCanvas = document.createElement("canvas");
      frameCanvas.width = video.videoWidth || 640;
      frameCanvas.height = video.videoHeight || 480;
      const ctx = frameCanvas.getContext("2d");
      if (!ctx) {
        setModalMessage("Unable to read live camera frame.");
        setSubmitting(false);
        return;
      }
      ctx.drawImage(video, 0, 0, frameCanvas.width, frameCanvas.height);

      const result = detector.detect(frameCanvas);
      const detections = result?.detections || [];
      const finalCount = detections.length;
      setPersonCount(finalCount);
      drawDetectionBoxes(
        overlayRef.current,
        frameCanvas.width,
        frameCanvas.height,
        detections
      );

      if (finalCount !== 1) {
        setModalMessage(
          finalCount === 0
            ? `${meta.title} blocked: No person detected in live camera.`
            : `${meta.title} blocked: ${finalCount} people detected. Only 1 person allowed.`
        );
        setSubmitting(false);
        return;
      }

      const photoBlob = await new Promise((resolve) =>
        frameCanvas.toBlob((blob) => resolve(blob), "image/jpeg", 0.9)
      );
      if (!photoBlob || photoBlob.size === 0) {
        setModalMessage("Unable to capture live verification frame. Please retry.");
        setSubmitting(false);
        return;
      }

      let location = null;
      let locationErr = "";
      try {
        location = await resolveExactLocation();
      } catch (err) {
        locationErr =
          err?.message ||
          "Unable to fetch GPS location. Allow browser location permission and retry.";
      }

      const hasToken = Boolean(localStorage.getItem("eams_access_token"));
      if (hasToken && (!location || typeof location.latitude !== "number" || typeof location.longitude !== "number")) {
        setModalMessage(
          locationErr ||
            "Exact GPS location is required by the backend to record attendance. Allow location access and retry."
        );
        setSubmitting(false);
        return;
      }

      await onVerified({
        punchType,
        cameraVerified: true,
        personCount: 1,
        verifiedAt: new Date().toISOString(),
        location,
        locationError: locationErr,
        photoBlob,
      });
      stopCamera();
    } catch (err) {
      setModalMessage(
        err?.message ||
          "Live verification or server submission failed. Please retry."
      );
    } finally {
      setSubmitting(false);
    }
  };

  if (!isOpen) return null;

  const detectorStatusTone = !detectorReady
    ? "neutral"
    : personCount === 1
      ? "valid"
      : personCount > 1
        ? "danger"
        : "warn";

  const detectorStatusText = detectorError
    ? detectorError
    : !detectorReady
      ? "Starting live 1-person verification..."
      : personCount === 1
        ? `Live Cam Verified: 1 person detected — ready for ${meta.title}`
        : personCount > 1
          ? `${personCount} people detected! Only 1 person allowed`
          : "No person detected — position 1 face in live camera";

  return (
    <div
      className="emp-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="checkin-modal-title"
    >
      <style>{`
        .emp-modal-backdrop {
          position: fixed;
          inset: 0;
          background: rgba(12, 27, 23, 0.72);
          backdrop-filter: blur(4px);
          display: grid;
          place-items: center;
          padding: 16px;
          z-index: 100;
        }
        .emp-modal-card {
          width: 100%;
          max-width: 560px;
          background: #ffffff;
          border-radius: 16px;
          border: 1px solid #d5e3db;
          box-shadow: 0 24px 48px rgba(0, 0, 0, 0.28);
          padding: 22px;
          display: flex;
          flex-direction: column;
          gap: 14px;
        }
        .emp-modal-head {
          display: flex;
          align-items: flex-start;
          justify-content: space-between;
          gap: 12px;
        }
        .emp-modal-head h3 {
          margin: 0;
          font-family: Manrope, sans-serif;
          font-size: 18px;
          font-weight: 800;
          color: #12342d;
        }
        .emp-modal-head p {
          margin: 3px 0 0;
          font-size: 12px;
          color: #5b7167;
        }
        .emp-modal-close {
          width: 34px;
          height: 34px;
          border-radius: 8px;
          border: 1px solid #d8e5dd;
          background: #f5f9f6;
          color: #205b46;
          display: grid;
          place-items: center;
          cursor: pointer;
        }
        .emp-modal-stage {
          position: relative;
          width: 100%;
          aspect-ratio: 4 / 3;
          border-radius: 12px;
          overflow: hidden;
          background: #0f221d;
          display: grid;
          place-items: center;
          color: #a9c9ba;
          font-size: 13px;
        }
        .emp-modal-stage video {
          width: 100%;
          height: 100%;
          object-fit: contain;
          display: block;
        }
        .emp-modal-live-tag {
          position: absolute;
          top: 12px;
          left: 12px;
          z-index: 2;
          display: inline-flex;
          align-items: center;
          gap: 6px;
          padding: 4px 10px;
          border-radius: 999px;
          background: rgba(15, 34, 29, 0.78);
          color: #ecfdf5;
          font-size: 11px;
          font-weight: 700;
          border: 1px solid rgba(110, 231, 183, 0.45);
        }
        .emp-modal-live-dot {
          width: 7px;
          height: 7px;
          border-radius: 50%;
          background: #22c55e;
        }
        .emp-modal-overlay {
          position: absolute;
          inset: 0;
          width: 100%;
          height: 100%;
          object-fit: contain;
          pointer-events: none;
        }
        .emp-modal-pill {
          display: inline-flex;
          align-items: center;
          gap: 8px;
          padding: 9px 13px;
          border-radius: 9px;
          font-size: 12px;
          font-weight: 700;
        }
        .emp-modal-pill.valid {
          background: #ecfdf5;
          color: #15803d;
          border: 1px solid #bbf7d0;
        }
        .emp-modal-pill.danger {
          background: #fff1f2;
          color: #be123c;
          border: 1px solid #fecdd3;
        }
        .emp-modal-pill.warn {
          background: #fffbeb;
          color: #b45309;
          border: 1px solid #fde68a;
        }
        .emp-modal-pill.neutral {
          background: #f1f5f3;
          color: #466156;
          border: 1px solid #d5e2da;
        }
        .emp-modal-actions {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          justify-content: space-between;
          gap: 10px;
          padding-top: 6px;
        }
        .emp-modal-btn-group {
          display: flex;
          flex-wrap: wrap;
          gap: 8px;
        }
        .emp-modal-btn {
          display: inline-flex;
          align-items: center;
          gap: 6px;
          height: 38px;
          padding: 0 14px;
          border-radius: 8px;
          font-size: 12px;
          font-weight: 700;
          border: 1px solid #d2e0d8;
          background: #ffffff;
          color: #205b46;
          cursor: pointer;
        }
        .emp-modal-btn.primary {
          background: #205b46;
          border-color: #205b46;
          color: #ffffff;
        }
        .emp-modal-btn.primary:disabled {
          opacity: 0.45;
          cursor: not-allowed;
        }
      `}</style>

      <div className="emp-modal-card">
        <div className="emp-modal-head">
          <div>
            <h3 id="checkin-modal-title">{meta.modalTitle}</h3>
            <p>
              Live webcam verification (1 person) + exact GPS location saved to attendance API
            </p>
          </div>
          <button
            type="button"
            className="emp-modal-close"
            onClick={() => {
              stopCamera();
              onClose();
            }}
            aria-label="Close live camera verification"
          >
            <X size={17} />
          </button>
        </div>

        <div className="emp-modal-stage">
          <span className="emp-modal-live-tag">
            <span className="emp-modal-live-dot" />
            LIVE CAM
          </span>
          {cameraError ? (
            <div style={{ padding: 20, textAlign: "center" }}>{cameraError}</div>
          ) : (
            <video ref={videoRef} autoPlay playsInline muted />
          )}
          <canvas ref={overlayRef} className="emp-modal-overlay" />
        </div>

        <div className={`emp-modal-pill ${detectorStatusTone}`} role="status">
          {personCount === 1 ? (
            <ShieldCheck size={16} />
          ) : personCount > 1 ? (
            <Users size={16} />
          ) : (
            <ShieldAlert size={16} />
          )}
          <span>{detectorStatusText}</span>
        </div>

        {modalMessage && (
          <div className="emp-modal-pill danger" role="alert">
            <span>{modalMessage}</span>
          </div>
        )}

        <div className="emp-modal-actions">
          <div className="emp-modal-btn-group">
            <button type="button" className="emp-modal-btn" onClick={startLiveCamera}>
              <Video size={14} />
              Retry Camera
            </button>
          </div>

          <div className="emp-modal-btn-group">
            <button
              type="button"
              className="emp-modal-btn"
              onClick={() => {
                stopCamera();
                onClose();
              }}
            >
              Cancel
            </button>
            <button
              type="button"
              className="emp-modal-btn primary"
              disabled={!detectorReady || !cameraReady || personCount !== 1 || submitting}
              onClick={handleConfirmLiveCheckIn}
            >
              <LogIn size={14} />
              {submitting ? "Verifying & Saving..." : meta.buttonText}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}

export function EmployeeShell({ employee, subtitle, children }) {
  const navigate = useNavigate();

  const handleLogout = () => {
    clearAuthSession();
    navigate("/login");
  };

  return (
    <div className="eams-shell">
      <aside className="eams-sidebar">
        <div className="eams-brand">
          <span>E</span>
          <div>
            EAMS
            <small>EMPLOYEE PORTAL</small>
          </div>
        </div>

        <p className="eams-nav-label">EMPLOYEE WORKSPACE</p>
        <nav aria-label="Employee Navigation">
          {EMPLOYEE_NAV_LINKS.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) => (isActive ? "active" : undefined)}
              >
                <Icon size={16} />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <button type="button" className="eams-logout" onClick={handleLogout}>
          <LogOut size={16} />
          <span>Logout</span>
        </button>
      </aside>

      <div className="eams-main">
        <header className="eams-topbar">
          <span>{subtitle || `${employee.employeeName} • ${employee.department}`}</span>
          <span className="eams-role-pill">{employee.employeeId}</span>
        </header>
        <main className="eams-content">{children}</main>
      </div>
    </div>
  );
}

export default function EmployeeAttendance() {
  const [employee, setEmployee] = useState(() => readStoredEmployee());
  const [currentTime, setCurrentTime] = useState(() => new Date());
  const [attendance, setAttendance] = useState(() => readTodayAttendance());
  const [historyRows, setHistoryRows] = useState(() => readEmployeeAttendanceHistory());
  const [statusFilter, setStatusFilter] = useState("ALL");

  const [activePunchType, setActivePunchType] = useState(null);
  const [locationBusy, setLocationBusy] = useState(false);
  const [locationError, setLocationError] = useState("");
  const [feedback, setFeedback] = useState("");

  useEffect(() => {
    const timer = setInterval(() => setCurrentTime(new Date()), 1000);
    return () => clearInterval(timer);
  }, []);

  const syncEmployeeScopedState = useCallback(() => {
    const currentEmp = readStoredEmployee();
    setEmployee(currentEmp);
    setAttendance(readTodayAttendance(currentEmp));
    setHistoryRows(readEmployeeAttendanceHistory(currentEmp));
  }, []);

  useEffect(() => {
    window.addEventListener("eams:attendance-updated", syncEmployeeScopedState);
    window.addEventListener("storage", syncEmployeeScopedState);
    return () => {
      window.removeEventListener("eams:attendance-updated", syncEmployeeScopedState);
      window.removeEventListener("storage", syncEmployeeScopedState);
    };
  }, [syncEmployeeScopedState]);

  useEffect(() => {
    let cancelled = false;
    loadEmployeeWorkspace({
      onEmployee: (merged) => {
        if (!cancelled) setEmployee(merged);
      },
      onAttendanceSynced: ({ todayEntry, historyRows: nextHistory }) => {
        if (cancelled) return;
        setAttendance(todayEntry);
        setHistoryRows(nextHistory);
      },
      onError: (msg) => {
        if (!cancelled) setLocationError(msg);
      },
    });
    return () => {
      cancelled = true;
    };
  }, []);

  const updateAttendance = (patch) => {
    setAttendance((prev) => {
      const next = { ...prev, date: getTodayIsoDate(), ...patch };
      writeTodayAttendance(next, employee);
      setHistoryRows(readEmployeeAttendanceHistory(employee));
      return next;
    });
  };

  const handleOpenPunchModal = (punchType) => {
    setFeedback("");
    setLocationError("");
    setActivePunchType(punchType);
  };

  const handleOpenCheckIn = () => {
    if (attendance.checkInTime) return;
    handleOpenPunchModal(PUNCH_TYPE.MORNING);
  };

  const handleLunchOut = () => {
    if (attendance.checkInTime && !attendance.lunchOutTime && !attendance.checkOutTime) {
      handleOpenPunchModal(PUNCH_TYPE.LUNCH);
    }
  };

  const handleLunchIn = () => {
    if (attendance.lunchOutTime && !attendance.lunchInTime && !attendance.checkOutTime) {
      handleOpenPunchModal(PUNCH_TYPE.LUNCH_END);
    }
  };

  const handleCheckOut = () => {
    if (
      attendance.checkInTime &&
      !attendance.checkOutTime &&
      (!attendance.lunchOutTime || attendance.lunchInTime)
    ) {
      handleOpenPunchModal(PUNCH_TYPE.EVENING);
    }
  };

  const handlePunchVerified = async (payload) => {
    const result = await submitEmployeePunch({
      employee,
      ...payload,
    });
    setActivePunchType(null);
    setAttendance(result.attendance);
    setHistoryRows(result.historyRows);
    setLocationError(result.locationError || "");
    setFeedback(result.message);
  };

  const handleResetToday = async () => {
    setLocationError("");
    const token = localStorage.getItem("eams_access_token");
    if (token) {
      try {
        const synced = await syncEmployeeAttendanceFromServer(employee);
        setAttendance(synced.todayEntry);
        setHistoryRows(synced.historyRows);
        setFeedback(
          synced.todayEntry.checkInTime
            ? "Synced today's attendance from server (submitted server punches cannot be deleted)."
            : "No attendance punches recorded on server for today."
        );
      } catch (err) {
        setLocationError(extractApiErrorMessage(err));
      }
      return;
    }

    setFeedback("Today's record cleared. Next Check-In will launch live camera verification.");
    const resetState = createEmptyAttendance(getTodayIsoDate());
    writeTodayAttendance(resetState, employee);
    setAttendance(resetState);
    setHistoryRows(readEmployeeAttendanceHistory(employee));
  };

  const attendanceStatus = attendance.checkOutTime
    ? "Day Completed"
    : attendance.lunchOutTime && !attendance.lunchInTime
      ? "On Lunch Break"
      : attendance.checkInTime
        ? "Working"
        : "Not Checked In";

  const statusTone = attendance.checkOutTime
    ? "completed"
    : attendance.lunchOutTime && !attendance.lunchInTime
      ? "break"
      : attendance.checkInTime
        ? "working"
        : "pending";

  const { lunchDurationMs, netWorkMs } = useMemo(() => {
    if (!attendance.checkInTime) return { lunchDurationMs: 0, netWorkMs: 0 };
    const startMs = new Date(attendance.checkInTime).getTime();
    const endMs = attendance.checkOutTime
      ? new Date(attendance.checkOutTime).getTime()
      : currentTime.getTime();
    let lunchMs = 0;
    if (attendance.lunchOutTime) {
      const lStart = new Date(attendance.lunchOutTime).getTime();
      const lEnd = attendance.lunchInTime
        ? new Date(attendance.lunchInTime).getTime()
        : currentTime.getTime();
      lunchMs = Math.max(0, lEnd - lStart);
    }
    return {
      lunchDurationMs: lunchMs,
      netWorkMs: Math.max(0, endMs - startMs - lunchMs),
    };
  }, [attendance, currentTime]);

  const personalLogs = useMemo(() => {
    const todayIso = getTodayIsoDate();
    const mapped = historyRows.map((entry) => {
      const isToday = entry.date === todayIso;
      const start = entry.checkInTime ? new Date(entry.checkInTime).getTime() : 0;
      const end = entry.checkOutTime
        ? new Date(entry.checkOutTime).getTime()
        : isToday
          ? currentTime.getTime()
          : start;
      let lunch = 0;
      if (entry.lunchOutTime) {
        const lStart = new Date(entry.lunchOutTime).getTime();
        const lEnd = entry.lunchInTime
          ? new Date(entry.lunchInTime).getTime()
          : end;
        lunch = Math.max(0, lEnd - lStart);
      }
      const workedMs = entry.checkInTime ? Math.max(0, end - start - lunch) : 0;

      return {
        date: entry.date,
        checkIn: formatClock(entry.checkInTime, false),
        lunchOut: formatClock(entry.lunchOutTime, false),
        lunchIn: formatClock(entry.lunchInTime, false),
        checkOut: formatClock(entry.checkOutTime, false),
        netHours: formatDurationMs(workedMs),
        location: entry.checkInLocation?.address || "—",
        coords: entry.checkInLocation
          ? `${entry.checkInLocation.latitude},${entry.checkInLocation.longitude}`
          : null,
        verified: Boolean(entry.cameraVerified),
        status: entry.checkInTime ? "PRESENT" : "ABSENT",
      };
    });

    if (statusFilter === "ALL") return mapped;
    return mapped.filter((row) => row.status === statusFilter);
  }, [historyRows, currentTime, statusFilter]);

  return (
    <EmployeeShell employee={employee}>
      <style>{`
        .emp-att {
          display: flex;
          flex-direction: column;
          gap: 20px;
        }
        .emp-att-head {
          display: flex;
          flex-wrap: wrap;
          align-items: flex-end;
          justify-content: space-between;
          gap: 16px;
        }
        .emp-att-status-pill {
          display: inline-flex;
          align-items: center;
          gap: 7px;
          height: 34px;
          padding: 0 14px;
          border-radius: 999px;
          font-size: 12px;
          font-weight: 700;
        }
        .emp-att-status-pill.working {
          background: #ecfdf5;
          color: #15803d;
          border: 1px solid #bbf7d0;
        }
        .emp-att-status-pill.break {
          background: #fffbeb;
          color: #b45309;
          border: 1px solid #fde68a;
        }
        .emp-att-status-pill.completed {
          background: #eff6ff;
          color: #1d4ed8;
          border: 1px solid #bfdbfe;
        }
        .emp-att-status-pill.pending {
          background: #f1f5f3;
          color: #4b6157;
          border: 1px solid #d5e2da;
        }
        .emp-att-grid {
          display: grid;
          grid-template-columns: 1.2fr 1fr;
          gap: 18px;
          align-items: start;
        }
        .emp-att-card {
          background: #ffffff;
          border: 1px solid #e2ece6;
          border-radius: 14px;
          padding: 22px;
          box-shadow: 0 2px 8px rgba(18, 52, 45, 0.04);
          display: flex;
          flex-direction: column;
          gap: 16px;
        }
        .emp-att-clock-bar {
          padding: 18px 20px;
          border-radius: 12px;
          background: linear-gradient(135deg, #12342d 0%, #205b46 100%);
          color: #ffffff;
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          justify-content: space-between;
          gap: 12px;
        }
        .emp-att-clock-bar h2 {
          margin: 0;
          font-family: Manrope, sans-serif;
          font-size: 28px;
          font-weight: 800;
          font-variant-numeric: tabular-nums;
        }
        .emp-att-clock-bar p {
          margin: 3px 0 0;
          font-size: 12px;
          color: #cde3d7;
        }
        .emp-att-btn-grid {
          display: grid;
          grid-template-columns: repeat(4, minmax(0, 1fr));
          gap: 10px;
        }
        .emp-att-btn {
          display: inline-flex;
          align-items: center;
          justify-content: center;
          gap: 7px;
          height: 42px;
          padding: 0 12px;
          border-radius: 9px;
          font-size: 12px;
          font-weight: 700;
          border: 1px solid transparent;
          cursor: pointer;
          transition: all 0.15s ease;
        }
        .emp-att-btn:disabled {
          opacity: 0.45;
          cursor: not-allowed;
        }
        .emp-att-btn.in {
          background: #205b46;
          color: #ffffff;
        }
        .emp-att-btn.in:hover:not(:disabled) {
          background: #174535;
        }
        .emp-att-btn.lunch {
          background: #fffbeb;
          color: #b45309;
          border-color: #fde68a;
        }
        .emp-att-btn.lunch:hover:not(:disabled) {
          background: #fef3c7;
        }
        .emp-att-btn.out {
          background: #fff1f2;
          color: #be123c;
          border-color: #fecdd3;
        }
        .emp-att-btn.out:hover:not(:disabled) {
          background: #ffe4e6;
        }
        .emp-att-tiles {
          display: grid;
          grid-template-columns: repeat(3, minmax(0, 1fr));
          gap: 10px;
        }
        .emp-att-tile {
          padding: 11px 13px;
          border-radius: 9px;
          background: #f6faf7;
          border: 1px solid #e2ece6;
        }
        .emp-att-tile span {
          display: block;
          font-size: 11px;
          color: #6b7f76;
          font-weight: 600;
        }
        .emp-att-tile strong {
          display: block;
          margin-top: 3px;
          font-size: 14px;
          color: #162e26;
          font-variant-numeric: tabular-nums;
        }
        .emp-att-verify-stack {
          display: flex;
          flex-direction: column;
          gap: 14px;
        }
        .emp-att-subcard {
          padding: 15px;
          border-radius: 12px;
          background: #f8fbf9;
          border: 1px solid #dfeae3;
          display: flex;
          flex-direction: column;
          gap: 11px;
        }
        .emp-att-subcard-head {
          display: flex;
          align-items: center;
          justify-content: space-between;
          gap: 10px;
          font-size: 13px;
          font-weight: 700;
          color: #183129;
        }
        .emp-att-mini-btn {
          display: inline-flex;
          align-items: center;
          gap: 5px;
          height: 33px;
          padding: 0 12px;
          border-radius: 7px;
          font-size: 11px;
          font-weight: 700;
          border: 1px solid #d0dfd6;
          background: #ffffff;
          color: #205b46;
          cursor: pointer;
        }
        .emp-att-alert {
          padding: 10px 14px;
          border-radius: 9px;
          background: #edf5ef;
          border: 1px solid #cde2d5;
          color: #1b4d3b;
          font-size: 12px;
          font-weight: 600;
        }
        .emp-att-alert.error {
          background: #fff1f2;
          border-color: #fecdd3;
          color: #be123c;
        }
        .emp-att-table-head {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          justify-content: space-between;
          gap: 12px;
        }
        .emp-att-table-head h2 {
          margin: 0;
          font-family: Manrope, sans-serif;
          font-size: 17px;
          font-weight: 800;
          color: #162e26;
        }
        .emp-att-select {
          height: 36px;
          padding: 0 12px;
          border-radius: 8px;
          border: 1px solid #d5e2da;
          font-size: 12px;
          color: #1e332b;
          background: #ffffff;
        }
        .emp-att-table-wrap {
          overflow-x: auto;
          border: 1px solid #e2ece6;
          border-radius: 11px;
        }
        .emp-att-table {
          width: 100%;
          border-collapse: collapse;
          font-size: 13px;
        }
        .emp-att-table th {
          text-align: left;
          padding: 12px 14px;
          font-size: 11px;
          text-transform: uppercase;
          letter-spacing: 0.04em;
          color: #637970;
          background: #f5f9f6;
          border-bottom: 1px solid #dde8e1;
          white-space: nowrap;
        }
        .emp-att-table td {
          padding: 13px 14px;
          border-bottom: 1px solid #edf3ef;
          color: #1e332b;
          vertical-align: middle;
          white-space: nowrap;
        }
        .emp-att-table tbody tr:last-child td {
          border-bottom: 0;
        }
        .emp-att-badge {
          display: inline-flex;
          align-items: center;
          gap: 5px;
          padding: 3px 10px;
          border-radius: 999px;
          font-size: 11px;
          font-weight: 700;
        }
        .emp-att-badge.present {
          background: #ecfdf5;
          color: #15803d;
        }
        .emp-att-badge.absent {
          background: #fff1f2;
          color: #be123c;
        }
        .emp-att-loc-cell {
          max-width: 240px;
          overflow: hidden;
          text-overflow: ellipsis;
          white-space: nowrap;
          font-size: 12px;
          color: #466156;
        }
        .emp-att-map-link {
          display: inline-flex;
          align-items: center;
          gap: 4px;
          font-size: 11px;
          font-weight: 700;
          color: #205b46;
          text-decoration: none;
        }
        .emp-att-map-link:hover {
          text-decoration: underline;
        }
        @media (max-width: 1050px) {
          .emp-att-grid {
            grid-template-columns: 1fr;
          }
        }
        @media (max-width: 680px) {
          .emp-att-btn-grid,
          .emp-att-tiles {
            grid-template-columns: 1fr;
          }
        }
      `}</style>

      <CheckInCameraModal
        isOpen={Boolean(activePunchType)}
        punchType={activePunchType || PUNCH_TYPE.MORNING}
        onClose={() => setActivePunchType(null)}
        onVerified={handlePunchVerified}
      />

      <div className="emp-att">
        <div className="emp-att-head">
          <div className="eams-page-title" style={{ marginBottom: 0 }}>
            <div>
              <p className="eams-eyebrow">ATTENDANCE CONSOLE</p>
              <h1>My Attendance</h1>
              <p>
                Every attendance punch verifies live camera (1 person only) and captures your
                exact GPS location for server recording.
              </p>
            </div>
          </div>

          <div style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap" }}>
            <span className={`emp-att-status-pill ${statusTone}`}>
              Status: {attendanceStatus}
            </span>
            <button type="button" className="emp-att-mini-btn" onClick={handleResetToday}>
              <RotateCcw size={13} />
              Reset Today
            </button>
          </div>
        </div>

        <div className="emp-att-grid">
          <section className="emp-att-card">
            <div className="emp-att-clock-bar">
              <div>
                <h2>{formatClock(currentTime, true)}</h2>
                <p>
                  {currentTime.toLocaleDateString("en-IN", {
                    weekday: "long",
                    day: "2-digit",
                    month: "long",
                    year: "numeric",
                  })}
                </p>
              </div>
              <div style={{ textAlign: "right" }}>
                <div style={{ fontSize: 11, color: "#cde3d7" }}>Net Hours Today</div>
                <strong style={{ fontSize: 18 }}>{formatDurationMs(netWorkMs)}</strong>
              </div>
            </div>

            {feedback && <div className="emp-att-alert">{feedback}</div>}
            {locationError && <div className="emp-att-alert error">{locationError}</div>}

            <div className="emp-att-btn-grid">
              <button
                type="button"
                className="emp-att-btn in"
                onClick={handleOpenCheckIn}
                disabled={Boolean(attendance.checkInTime)}
              >
                <Camera size={15} />
                {attendance.checkInTime ? "Checked In" : "Check In"}
              </button>

              <button
                type="button"
                className="emp-att-btn lunch"
                onClick={handleLunchOut}
                disabled={
                  !attendance.checkInTime ||
                  Boolean(attendance.lunchOutTime) ||
                  Boolean(attendance.checkOutTime)
                }
              >
                <Coffee size={15} />
                {attendance.lunchOutTime ? "Lunch Out Done" : "Lunch Out"}
              </button>

              <button
                type="button"
                className="emp-att-btn lunch"
                onClick={handleLunchIn}
                disabled={
                  !attendance.lunchOutTime ||
                  Boolean(attendance.lunchInTime) ||
                  Boolean(attendance.checkOutTime)
                }
              >
                <Coffee size={15} />
                {attendance.lunchInTime ? "Lunch In Done" : "Lunch In"}
              </button>

              <button
                type="button"
                className="emp-att-btn out"
                onClick={handleCheckOut}
                disabled={
                  !attendance.checkInTime ||
                  Boolean(attendance.checkOutTime) ||
                  (Boolean(attendance.lunchOutTime) && !attendance.lunchInTime)
                }
              >
                <LogOut size={15} />
                {attendance.checkOutTime ? "Checked Out" : "Check Out"}
              </button>
            </div>

            <div className="emp-att-tiles">
              <div className="emp-att-tile">
                <span>Check In</span>
                <strong>{formatClock(attendance.checkInTime)}</strong>
              </div>
              <div className="emp-att-tile">
                <span>Lunch Out</span>
                <strong>{formatClock(attendance.lunchOutTime)}</strong>
              </div>
              <div className="emp-att-tile">
                <span>Lunch In</span>
                <strong>{formatClock(attendance.lunchInTime)}</strong>
              </div>
              <div className="emp-att-tile">
                <span>Check Out</span>
                <strong>{formatClock(attendance.checkOutTime)}</strong>
              </div>
              <div className="emp-att-tile">
                <span>Lunch Duration</span>
                <strong>{formatDurationMs(lunchDurationMs)}</strong>
              </div>
              <div className="emp-att-tile">
                <span>Net Work Time</span>
                <strong>{formatDurationMs(netWorkMs)}</strong>
              </div>
            </div>
          </section>

          <section className="emp-att-card">
            <div className="emp-att-verify-stack">
              <div className="emp-att-subcard">
                <div className="emp-att-subcard-head">
                  <span style={{ display: "inline-flex", alignItems: "center", gap: 6 }}>
                    <Video size={16} /> Live Camera Verification Status
                  </span>
                  {attendance.cameraVerified && (
                    <span className="emp-att-badge present" style={{ fontSize: 10 }}>
                      <ShieldCheck size={12} /> 1 Person Verified
                    </span>
                  )}
                </div>

                {attendance.cameraVerified ? (
                  <div
                    style={{
                      padding: "12px 14px",
                      borderRadius: 9,
                      background: "#ecfdf5",
                      border: "1px solid #bbf7d0",
                      color: "#065f46",
                      fontSize: 12,
                      lineHeight: 1.5,
                      fontWeight: 600,
                    }}
                  >
                    Live webcam verified strictly <strong>1 person</strong> at{" "}
                    <strong>{formatClock(attendance.verifiedAt || attendance.checkInTime)}</strong>
                    . No photo or snapshot was saved.
                  </div>
                ) : (
                  <p style={{ margin: 0, fontSize: 12, color: "#6b7f76" }}>
                    Clicking <strong>Check In</strong> opens the live webcam verifier and confirms
                    strictly 1 person in frame (no snapshots stored).
                  </p>
                )}
              </div>

              <div className="emp-att-subcard">
                <div className="emp-att-subcard-head">
                  <span style={{ display: "inline-flex", alignItems: "center", gap: 6 }}>
                    <MapPin size={16} /> Exact Check-In Location
                  </span>
                  {attendance.checkInLocation && (
                    <span className="emp-att-badge present" style={{ fontSize: 10 }}>
                      <ShieldCheck size={12} /> GPS Captured
                    </span>
                  )}
                </div>

                {attendance.checkInLocation ? (
                  <div style={{ fontSize: 12, lineHeight: 1.5, color: "#1e332b" }}>
                    <p style={{ margin: "0 0 6px", fontWeight: 700 }}>
                      {attendance.checkInLocation.address}
                    </p>
                    <p style={{ margin: "0 0 6px", color: "#5b7167" }}>
                      Lat {attendance.checkInLocation.latitude}, Lng{" "}
                      {attendance.checkInLocation.longitude} (±{attendance.checkInLocation.accuracy}m)
                    </p>
                    <a
                      className="emp-att-map-link"
                      href={`https://www.google.com/maps?q=${attendance.checkInLocation.latitude},${attendance.checkInLocation.longitude}`}
                      target="_blank"
                      rel="noreferrer"
                    >
                      View Exact Pin on Maps <ExternalLink size={12} />
                    </a>
                  </div>
                ) : (
                  <p style={{ margin: 0, fontSize: 12, color: "#6b7f76" }}>
                    Exact GPS location is captured automatically when live Check-In completes.
                  </p>
                )}

                <div>
                  <button
                    type="button"
                    className="emp-att-mini-btn"
                    disabled={locationBusy}
                    onClick={async () => {
                      setLocationBusy(true);
                      setLocationError("");
                      try {
                        const loc = await resolveExactLocation();
                        updateAttendance({ checkInLocation: loc });
                        setFeedback("Exact GPS location refreshed.");
                      } catch (err) {
                        setLocationError(err?.message || "Unable to access GPS.");
                      } finally {
                        setLocationBusy(false);
                      }
                    }}
                  >
                    <RefreshCw size={13} />
                    {locationBusy ? "Detecting GPS..." : "Refresh Location"}
                  </button>
                </div>
              </div>
            </div>
          </section>
        </div>

        <section className="emp-att-card">
          <div className="emp-att-table-head">
            <div>
              <h2>My Attendance Log ({employee.employeeName})</h2>
              <p style={{ margin: "3px 0 0", fontSize: 12, color: "#70857c" }}>
                Your recorded check-in, lunch, check-out, and exact location logs
              </p>
            </div>
            <select
              className="emp-att-select"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              aria-label="Filter attendance history by status"
            >
              <option value="ALL">All Statuses</option>
              <option value="PRESENT">Present Only</option>
              <option value="ABSENT">Absent Only</option>
            </select>
          </div>

          <div className="emp-att-table-wrap">
            <table className="emp-att-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Check In</th>
                  <th>Lunch Out</th>
                  <th>Lunch In</th>
                  <th>Check Out</th>
                  <th>Net Hours</th>
                  <th>Location</th>
                  <th>Verification</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {personalLogs.length === 0 ? (
                  <tr>
                    <td
                      colSpan={9}
                      style={{ textAlign: "center", padding: "28px 16px", color: "#6b7f76" }}
                    >
                      No attendance recorded for {employee.employeeName} yet. Click{" "}
                      <strong>Check In</strong> above to log your attendance via live camera.
                    </td>
                  </tr>
                ) : (
                  personalLogs.map((row) => {
                    const isPresent = row.status === "PRESENT";
                    return (
                      <tr key={row.date}>
                        <td>
                          <strong>{row.date}</strong>
                        </td>
                        <td>{row.checkIn}</td>
                        <td>{row.lunchOut}</td>
                        <td>{row.lunchIn}</td>
                        <td>{row.checkOut}</td>
                        <td>
                          <strong>{row.netHours}</strong>
                        </td>
                        <td>
                          <div className="emp-att-loc-cell" title={row.location}>
                            {row.coords ? (
                              <a
                                className="emp-att-map-link"
                                href={`https://www.google.com/maps?q=${row.coords}`}
                                target="_blank"
                                rel="noreferrer"
                              >
                                {row.location}
                              </a>
                            ) : (
                              row.location
                            )}
                          </div>
                        </td>
                        <td>
                          {row.verified ? (
                            <span className="emp-att-badge present">
                              <Video size={11} /> Live Cam (1 Person)
                            </span>
                          ) : (
                            <span style={{ fontSize: 12, color: "#82928a" }}>—</span>
                          )}
                        </td>
                        <td>
                          <span className={`emp-att-badge ${isPresent ? "present" : "absent"}`}>
                            {isPresent ? <CheckCircle2 size={12} /> : <XCircle size={12} />}
                            {row.status}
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
    </EmployeeShell>
  );
}
