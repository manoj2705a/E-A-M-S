import { useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
  ArrowLeft,
  BadgeCheck,
  Building2,
  Check,
  CheckCircle2,
  Copy,
  Eye,
  EyeOff,
  KeyRound,
  Mail,
  Phone,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  User,
  UserPlus,
  XCircle,
} from "lucide-react";
import api from "../../services/api";
import HRWorkspaceShell from "./HRWorkspaceShell";

export const HR_DIRECTORY_STORAGE_KEY = "eams_hr_registered_employees";

const DEPARTMENT_SUGGESTIONS = [
  "Engineering",
  "Human Resources",
  "Finance",
  "Operations",
  "Product",
  "Sales",
  "Marketing",
  "Support",
];

const INITIAL_VALUES = {
  employeeName: "",
  employeeId: "",
  phoneNumber: "",
  department: "",
  designation: "",
  email: "",
  password: "",
  confirmPassword: "",
};

const PASSWORD_RULES = [
  {
    id: "length",
    label: "8 to 72 characters",
    test: (pw) => pw.length >= 8 && pw.length <= 72,
  },
  {
    id: "upper",
    label: "At least 1 uppercase letter (A–Z)",
    test: (pw) => /[A-Z]/.test(pw),
  },
  {
    id: "lower",
    label: "At least 1 lowercase letter (a–z)",
    test: (pw) => /[a-z]/.test(pw),
  },
  {
    id: "digit",
    label: "At least 1 number (0–9)",
    test: (pw) => /\d/.test(pw),
  },
  {
    id: "special",
    label: "Special character & no spaces",
    test: (pw) => pw.length > 0 && /[^A-Za-z0-9\s]/.test(pw) && !/\s/.test(pw),
  },
];

function validateField(name, value, allValues) {
  const trimmed = String(value || "").trim();

  switch (name) {
    case "employeeName":
      if (!trimmed) return "Employee name is required.";
      if (trimmed.length < 2 || trimmed.length > 100) {
        return "Employee name must be between 2 and 100 characters.";
      }
      if (!/^[A-Za-z][A-Za-z\s.'-]*$/.test(trimmed)) {
        return "Use letters, spaces, dots, apostrophes, or hyphens only.";
      }
      return "";

    case "employeeId":
      if (!trimmed) return "Employee ID is required.";
      if (trimmed.length < 3 || trimmed.length > 50) {
        return "Employee ID must be between 3 and 50 characters.";
      }
      if (!/^[A-Za-z0-9_-]+$/.test(trimmed)) {
        return "Employee ID may contain only letters, numbers, hyphens (-), and underscores (_).";
      }
      return "";

    case "phoneNumber":
      if (!trimmed) return "Phone number is required.";
      if (!/^\+?[0-9]{10,15}$/.test(trimmed)) {
        return "Enter 10 to 15 digits (may start with + country code).";
      }
      return "";

    case "department":
      if (!trimmed) return "Department is required.";
      if (trimmed.length < 2 || trimmed.length > 100) {
        return "Department must be between 2 and 100 characters.";
      }
      return "";

    case "email":
      if (!trimmed) return "Login email address is required.";
      if (trimmed.length > 150) return "Email must not exceed 150 characters.";
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(trimmed)) {
        return "Enter a valid company email address.";
      }
      return "";

    case "password": {
      const raw = String(value || "");
      if (!raw) return "Initial login password is required.";
      if (raw.length < 8 || raw.length > 72) {
        return "Password must be between 8 and 72 characters.";
      }
      if (!/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])\S+$/.test(raw)) {
        return "Password must include uppercase, lowercase, digit, special character, and no spaces.";
      }
      return "";
    }

    case "confirmPassword": {
      const raw = String(value || "");
      if (!raw) return "Confirm the assigned password.";
      if (raw !== String(allValues.password || "")) {
        return "Passwords do not match.";
      }
      return "";
    }

    default:
      return "";
  }
}

function validateAll(values) {
  const fieldsToValidate = [
    "employeeName",
    "employeeId",
    "phoneNumber",
    "department",
    "email",
    "password",
    "confirmPassword",
  ];
  const nextErrors = {};
  for (const field of fieldsToValidate) {
    const err = validateField(field, values[field], values);
    if (err) {
      nextErrors[field] = err;
    }
  }
  return nextErrors;
}

function generateEmployeeId() {
  const randomNum = 1000 + Math.floor(Math.random() * 8999);
  return `EMP-${randomNum}`;
}

function generateStrongPassword(length = 12) {
  const upper = "ABCDEFGHJKLMNPQRSTUVWXYZ";
  const lower = "abcdefghjkmnpqrstuvwxyz";
  const digits = "23456789";
  const specials = "@#$!%&*?";
  const all = upper + lower + digits + specials;

  const pick = (pool) => {
    const arr = new Uint32Array(1);
    window.crypto.getRandomValues(arr);
    return pool[arr[0] % pool.length];
  };

  const chars = [pick(upper), pick(lower), pick(digits), pick(specials)];
  while (chars.length < length) {
    chars.push(pick(all));
  }

  for (let i = chars.length - 1; i > 0; i--) {
    const arr = new Uint32Array(1);
    window.crypto.getRandomValues(arr);
    const j = arr[0] % (i + 1);
    [chars[i], chars[j]] = [chars[j], chars[i]];
  }
  return chars.join("");
}

export function readProvisionedEmployees() {
  try {
    const raw = localStorage.getItem(HR_DIRECTORY_STORAGE_KEY);
    const parsed = raw ? JSON.parse(raw) : [];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function saveProvisionedEmployee(entry) {
  try {
    const existing = readProvisionedEmployees().filter(
      (item) => item.employeeId !== entry.employeeId
    );
    const updated = [entry, ...existing].slice(0, 200);
    localStorage.setItem(HR_DIRECTORY_STORAGE_KEY, JSON.stringify(updated));
    window.dispatchEvent(new Event("eams:attendance-updated"));
    return updated;
  } catch {
    return [entry];
  }
}

export default function EmployeeRegistration() {
  const navigate = useNavigate();
  const [values, setValues] = useState(INITIAL_VALUES);
  const [errors, setErrors] = useState({});
  const [touched, setTouched] = useState({});
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [revealIssuedPassword, setRevealIssuedPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [serverError, setServerError] = useState("");
  const [provisionedAccount, setProvisionedAccount] = useState(null);
  const [copiedCreds, setCopiedCreds] = useState(false);
  const [recentDirectory, setRecentDirectory] = useState(() => readProvisionedEmployees());

  const passwordChecks = useMemo(
    () => PASSWORD_RULES.map((rule) => ({ ...rule, passed: rule.test(values.password) })),
    [values.password]
  );

  const handleFieldChange = (event) => {
    const { name, value } = event.target;
    const nextValues = { ...values, [name]: value };
    setValues(nextValues);
    setServerError("");

    if (touched[name]) {
      setErrors((prev) => ({
        ...prev,
        [name]: validateField(name, value, nextValues),
      }));
    }

    if (name === "password" && touched.confirmPassword) {
      setErrors((prev) => ({
        ...prev,
        confirmPassword: validateField(
          "confirmPassword",
          nextValues.confirmPassword,
          nextValues
        ),
      }));
    }
  };

  const handleFieldBlur = (event) => {
    const { name, value } = event.target;
    setTouched((prev) => ({ ...prev, [name]: true }));
    setErrors((prev) => ({
      ...prev,
      [name]: validateField(name, value, values),
    }));
  };

  const handleAutoEmployeeId = () => {
    const nextId = generateEmployeeId();
    const nextValues = { ...values, employeeId: nextId };
    setValues(nextValues);
    setTouched((prev) => ({ ...prev, employeeId: true }));
    setErrors((prev) => ({
      ...prev,
      employeeId: validateField("employeeId", nextId, nextValues),
    }));
  };

  const handleSuggestEmail = () => {
    const cleanSlug = values.employeeName
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9\s]/g, "")
      .replace(/\s+/g, ".");
    const fallbackSlug = values.employeeId.trim().toLowerCase() || "employee";
    const suggested = `${cleanSlug || fallbackSlug}@company.com`;
    const nextValues = { ...values, email: suggested };
    setValues(nextValues);
    setTouched((prev) => ({ ...prev, email: true }));
    setErrors((prev) => ({
      ...prev,
      email: validateField("email", suggested, nextValues),
    }));
  };

  const handleGeneratePassword = () => {
    const generated = generateStrongPassword(12);
    const nextValues = {
      ...values,
      password: generated,
      confirmPassword: generated,
    };
    setValues(nextValues);
    setTouched((prev) => ({ ...prev, password: true, confirmPassword: true }));
    setErrors((prev) => ({
      ...prev,
      password: "",
      confirmPassword: "",
    }));
    setShowPassword(true);
    setShowConfirmPassword(true);
  };

  const handleClear = () => {
    setValues(INITIAL_VALUES);
    setErrors({});
    setTouched({});
    setServerError("");
    setShowPassword(false);
    setShowConfirmPassword(false);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setServerError("");
    setCopiedCreds(false);

    const allTouched = {
      employeeName: true,
      employeeId: true,
      phoneNumber: true,
      department: true,
      email: true,
      password: true,
      confirmPassword: true,
    };
    setTouched(allTouched);

    const validationErrors = validateAll(values);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    const payload = {
      employeeName: values.employeeName.trim(),
      employeeId: values.employeeId.trim(),
      email: values.email.trim().toLowerCase(),
      phoneNumber: values.phoneNumber.trim(),
      department: values.department.trim(),
      password: values.password,
    };

    try {
      setSubmitting(true);
      const { data } = await api.post("/api/auth/register", payload);

      const summaryEntry = {
        employeeId: payload.employeeId,
        employeeName: payload.employeeName,
        email: payload.email,
        phoneNumber: payload.phoneNumber,
        department: payload.department,
        designation: values.designation.trim() || "Employee",
        createdAt: new Date().toISOString(),
        message: data?.message || "Employee registered successfully",
      };

      const nextDirectory = saveProvisionedEmployee(summaryEntry);
      setRecentDirectory(nextDirectory);

      setProvisionedAccount({
        ...summaryEntry,
        assignedPassword: payload.password,
      });
      setRevealIssuedPassword(false);
      handleClear();
    } catch (err) {
      const responseData = err?.response?.data;
      if (responseData?.fieldErrors && typeof responseData.fieldErrors === "object") {
        setErrors((prev) => ({ ...prev, ...responseData.fieldErrors }));
      }
      if (!err?.response) {
        setServerError(
          "Unable to reach the backend server (http://localhost:8080). Verify Spring Boot is running so the employee account can be saved."
        );
      } else {
        setServerError(
          responseData?.message ||
            err.message ||
            "Registration failed. Please verify the entered employee details."
        );
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleCopyCredentials = async () => {
    if (!provisionedAccount) return;
    const text = [
      `Welcome to EAMS, ${provisionedAccount.employeeName}!`,
      `Employee ID: ${provisionedAccount.employeeId}`,
      `Department: ${provisionedAccount.department}`,
      `Portal URL: ${window.location.origin}/login`,
      `Login Email ID: ${provisionedAccount.email}`,
      `Temporary Password: ${provisionedAccount.assignedPassword}`,
    ].join("\n");

    try {
      await navigator.clipboard.writeText(text);
      setCopiedCreds(true);
      window.setTimeout(() => setCopiedCreds(false), 3000);
    } catch {
      setServerError("Clipboard access was blocked by the browser. Copy credentials manually.");
    }
  };

  return (
    <HRWorkspaceShell role="HR">
      <style>{`
        .hr-reg-page {
          display: flex;
          flex-direction: column;
          gap: 20px;
        }
        .hr-reg-topbar {
          display: flex;
          flex-wrap: wrap;
          align-items: flex-end;
          justify-content: space-between;
          gap: 14px;
        }
        .hr-reg-back-btn {
          display: inline-flex;
          align-items: center;
          gap: 7px;
          padding: 9px 14px;
          border-radius: 9px;
          border: 1px solid #d5e2db;
          background: #ffffff;
          color: #183129;
          font-size: 13px;
          font-weight: 600;
          text-decoration: none;
          cursor: pointer;
          transition: border-color 0.15s ease, background 0.15s ease;
        }
        .hr-reg-back-btn:hover {
          background: #edf5ef;
          border-color: #9ecbb6;
        }
        .hr-reg-grid {
          display: grid;
          grid-template-columns: 1.5fr 1fr;
          gap: 20px;
          align-items: start;
        }
        .hr-reg-card {
          background: #ffffff;
          border: 1px solid #e2ece6;
          border-radius: 16px;
          padding: 24px;
          box-shadow: 0 4px 18px rgba(18, 52, 45, 0.04);
        }
        .hr-reg-section-head {
          display: flex;
          align-items: center;
          justify-content: space-between;
          gap: 10px;
          padding-bottom: 12px;
          margin-bottom: 16px;
          border-bottom: 1px solid #ebf2ee;
        }
        .hr-reg-section-title {
          display: inline-flex;
          align-items: center;
          gap: 8px;
          font-family: Manrope, sans-serif;
          font-size: 15px;
          font-weight: 700;
          color: #162e26;
          margin: 0;
        }
        .hr-reg-badge {
          padding: 4px 10px;
          border-radius: 999px;
          background: #ecfdf5;
          border: 1px solid #bbf7d0;
          color: #065f46;
          font-size: 11px;
          font-weight: 700;
        }
        .hr-reg-fields {
          display: grid;
          grid-template-columns: repeat(2, minmax(0, 1fr));
          gap: 14px;
        }
        .hr-reg-field {
          display: flex;
          flex-direction: column;
          gap: 6px;
        }
        .hr-reg-field.full {
          grid-column: 1 / -1;
        }
        .hr-reg-label-row {
          display: flex;
          align-items: center;
          justify-content: space-between;
          gap: 8px;
        }
        .hr-reg-label {
          font-size: 12px;
          font-weight: 700;
          color: #264238;
        }
        .hr-reg-req {
          color: #dc2626;
          margin-left: 2px;
        }
        .hr-reg-mini-btn {
          border: 0;
          background: transparent;
          color: #059669;
          font-size: 11px;
          font-weight: 700;
          cursor: pointer;
          padding: 0;
          display: inline-flex;
          align-items: center;
          gap: 4px;
        }
        .hr-reg-mini-btn:hover {
          text-decoration: underline;
        }
        .hr-reg-input-wrap {
          position: relative;
          display: flex;
          align-items: center;
        }
        .hr-reg-input-icon {
          position: absolute;
          left: 11px;
          color: #70857c;
          pointer-events: none;
        }
        .hr-reg-input {
          width: 100%;
          height: 40px;
          padding: 0 12px 0 36px;
          border-radius: 9px;
          border: 1px solid #d5e2db;
          background: #fcfefd;
          color: #162e26;
          font-size: 13px;
          transition: border-color 0.15s ease, box-shadow 0.15s ease;
        }
        .hr-reg-input.no-icon {
          padding-left: 12px;
        }
        .hr-reg-input.has-toggle {
          padding-right: 38px;
        }
        .hr-reg-input:focus {
          outline: none;
          border-color: #059669;
          box-shadow: 0 0 0 3px rgba(5, 150, 105, 0.12);
          background: #ffffff;
        }
        .hr-reg-input.error {
          border-color: #dc2626;
          background: #fffafa;
        }
        .hr-reg-eye-btn {
          position: absolute;
          right: 10px;
          border: 0;
          background: transparent;
          color: #5a6e65;
          cursor: pointer;
          display: grid;
          place-items: center;
          padding: 4px;
        }
        .hr-reg-error {
          font-size: 11px;
          color: #dc2626;
          font-weight: 600;
        }
        .hr-reg-hint {
          font-size: 11px;
          color: #6b7f76;
        }
        .hr-reg-dept-chips {
          display: flex;
          flex-wrap: wrap;
          gap: 6px;
          margin-top: 2px;
        }
        .hr-reg-dept-chip {
          padding: 3px 9px;
          border-radius: 999px;
          border: 1px solid #dce8e1;
          background: #f5f9f6;
          color: #365749;
          font-size: 11px;
          font-weight: 600;
          cursor: pointer;
        }
        .hr-reg-dept-chip.active {
          background: #12342d;
          border-color: #12342d;
          color: #ffffff;
        }
        .hr-reg-rules {
          display: grid;
          grid-template-columns: repeat(2, minmax(0, 1fr));
          gap: 6px 12px;
          padding: 12px 14px;
          border-radius: 10px;
          background: #f8fbf9;
          border: 1px solid #e6eeea;
        }
        .hr-reg-rule {
          display: flex;
          align-items: center;
          gap: 6px;
          font-size: 11px;
          color: #6b7f76;
          font-weight: 500;
        }
        .hr-reg-rule.ok {
          color: #065f46;
          font-weight: 700;
        }
        .hr-reg-actions {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          gap: 10px;
          margin-top: 20px;
          padding-top: 16px;
          border-top: 1px solid #ebf2ee;
        }
        .hr-reg-submit {
          height: 42px;
          padding: 0 20px;
          border-radius: 10px;
          border: 0;
          background: linear-gradient(135deg, #12342d 0%, #059669 100%);
          color: #ffffff;
          font-size: 13px;
          font-weight: 700;
          display: inline-flex;
          align-items: center;
          gap: 8px;
          cursor: pointer;
          box-shadow: 0 6px 16px rgba(18, 52, 45, 0.18);
        }
        .hr-reg-submit:disabled {
          opacity: 0.65;
          cursor: not-allowed;
        }
        .hr-reg-clear {
          height: 42px;
          padding: 0 16px;
          border-radius: 10px;
          border: 1px solid #d5e2db;
          background: #ffffff;
          color: #466057;
          font-size: 13px;
          font-weight: 600;
          cursor: pointer;
        }
        .hr-reg-alert {
          display: flex;
          align-items: flex-start;
          gap: 10px;
          padding: 12px 14px;
          border-radius: 10px;
          font-size: 13px;
          font-weight: 600;
          margin-bottom: 16px;
        }
        .hr-reg-alert.error {
          background: #fef2f2;
          border: 1px solid #fecaca;
          color: #991b1b;
        }
        .hr-reg-alert.success {
          background: #ecfdf5;
          border: 1px solid #a7f3d0;
          color: #065f46;
        }
        .hr-reg-preview-row {
          display: flex;
          align-items: center;
          gap: 12px;
          margin-bottom: 14px;
        }
        .hr-reg-avatar {
          width: 48px;
          height: 48px;
          border-radius: 12px;
          background: linear-gradient(135deg, #12342d 0%, #059669 100%);
          color: #ffffff;
          display: grid;
          place-items: center;
          font-weight: 800;
          font-size: 16px;
          flex-shrink: 0;
        }
        .hr-reg-kv {
          display: grid;
          gap: 8px;
        }
        .hr-reg-kv-item {
          display: flex;
          justify-content: space-between;
          align-items: center;
          gap: 10px;
          padding: 9px 12px;
          border-radius: 9px;
          background: #f8fbf9;
          border: 1px solid #ebf2ee;
          font-size: 12px;
        }
        .hr-reg-kv-item span {
          color: #6b7f76;
          font-weight: 600;
        }
        .hr-reg-kv-item strong {
          color: #162e26;
          word-break: break-all;
          text-align: right;
        }
        .hr-reg-copy-btn {
          width: 100%;
          height: 39px;
          border-radius: 9px;
          border: 1px solid #059669;
          background: #ecfdf5;
          color: #065f46;
          font-size: 12px;
          font-weight: 700;
          display: inline-flex;
          align-items: center;
          justify-content: center;
          gap: 7px;
          cursor: pointer;
          margin-top: 12px;
        }
        .hr-reg-table {
          width: 100%;
          border-collapse: collapse;
          font-size: 13px;
        }
        .hr-reg-table th {
          text-align: left;
          padding: 10px 12px;
          font-size: 11px;
          text-transform: uppercase;
          letter-spacing: 0.04em;
          color: #70857c;
          border-bottom: 1px solid #e6eeea;
        }
        .hr-reg-table td {
          padding: 11px 12px;
          border-bottom: 1px solid #f0f5f2;
          color: #20332d;
        }
        @media (max-width: 1024px) {
          .hr-reg-grid {
            grid-template-columns: 1fr;
          }
        }
        @media (max-width: 640px) {
          .hr-reg-fields,
          .hr-reg-rules {
            grid-template-columns: 1fr;
          }
        }
      `}</style>

      <div className="hr-reg-page">
        <div className="hr-reg-topbar">
          <div className="eams-page-title" style={{ marginBottom: 0 }}>
            <div>
              <p className="eams-eyebrow">HR ONBOARDING • CREDENTIAL PROVISIONING</p>
              <h1>Register New Employee</h1>
              <p>
                Create an official employee account and issue the Email ID and Password
                for Employee Portal login.
              </p>
            </div>
          </div>

          <Link to="/hr/dashboard" className="hr-reg-back-btn">
            <ArrowLeft size={15} />
            Back to HR Dashboard
          </Link>
        </div>

        <div className="hr-reg-grid">
          <section className="hr-reg-card" aria-labelledby="hr-reg-form-heading">
            {serverError && (
              <div className="hr-reg-alert error" role="alert">
                <XCircle size={18} style={{ flexShrink: 0, marginTop: 1 }} />
                <span>{serverError}</span>
              </div>
            )}

            {provisionedAccount && (
              <div className="hr-reg-alert success" role="status">
                <CheckCircle2 size={18} style={{ flexShrink: 0, marginTop: 1 }} />
                <span>
                  {provisionedAccount.employeeName} ({provisionedAccount.employeeId}) has
                  been registered. Login credentials are ready in the handover panel.
                </span>
              </div>
            )}

            <form onSubmit={handleSubmit} noValidate>
              <div className="hr-reg-section-head">
                <h2 id="hr-reg-form-heading" className="hr-reg-section-title">
                  <User size={16} />
                  1. Employee Profile Details
                </h2>
                <span className="hr-reg-badge">HR Managed</span>
              </div>

              <div className="hr-reg-fields" style={{ marginBottom: 22 }}>
                <div className="hr-reg-field">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-name" className="hr-reg-label">
                      Full Name<span className="hr-reg-req">*</span>
                    </label>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <User size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-name"
                      name="employeeName"
                      type="text"
                      value={values.employeeName}
                      onChange={handleFieldChange}
                      onBlur={handleFieldBlur}
                      placeholder="e.g. Aarav Sharma"
                      maxLength={100}
                      className={`hr-reg-input ${
                        touched.employeeName && errors.employeeName ? "error" : ""
                      }`}
                    />
                  </div>
                  {touched.employeeName && errors.employeeName && (
                    <span className="hr-reg-error">{errors.employeeName}</span>
                  )}
                </div>

                <div className="hr-reg-field">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-id" className="hr-reg-label">
                      Employee ID<span className="hr-reg-req">*</span>
                    </label>
                    <button
                      type="button"
                      className="hr-reg-mini-btn"
                      onClick={handleAutoEmployeeId}
                    >
                      <RefreshCw size={11} />
                      Auto-ID
                    </button>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <BadgeCheck size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-id"
                      name="employeeId"
                      type="text"
                      value={values.employeeId}
                      onChange={handleFieldChange}
                      onBlur={handleFieldBlur}
                      placeholder="e.g. EMP-1024"
                      maxLength={50}
                      className={`hr-reg-input ${
                        touched.employeeId && errors.employeeId ? "error" : ""
                      }`}
                    />
                  </div>
                  {touched.employeeId && errors.employeeId ? (
                    <span className="hr-reg-error">{errors.employeeId}</span>
                  ) : (
                    <span className="hr-reg-hint">
                      3–50 chars (letters, numbers, hyphens, underscores)
                    </span>
                  )}
                </div>

                <div className="hr-reg-field">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-phone" className="hr-reg-label">
                      Phone Number<span className="hr-reg-req">*</span>
                    </label>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <Phone size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-phone"
                      name="phoneNumber"
                      type="tel"
                      inputMode="tel"
                      value={values.phoneNumber}
                      onChange={handleFieldChange}
                      onBlur={handleFieldBlur}
                      placeholder="e.g. +919876543210 or 9876543210"
                      maxLength={16}
                      className={`hr-reg-input ${
                        touched.phoneNumber && errors.phoneNumber ? "error" : ""
                      }`}
                    />
                  </div>
                  {touched.phoneNumber && errors.phoneNumber && (
                    <span className="hr-reg-error">{errors.phoneNumber}</span>
                  )}
                </div>

                <div className="hr-reg-field">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-designation" className="hr-reg-label">
                      Designation
                    </label>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <Building2 size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-designation"
                      name="designation"
                      type="text"
                      value={values.designation}
                      onChange={handleFieldChange}
                      placeholder="e.g. Software Engineer"
                      maxLength={80}
                      className="hr-reg-input"
                    />
                  </div>
                  <span className="hr-reg-hint">Optional role title for directory preview</span>
                </div>

                <div className="hr-reg-field full">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-dept" className="hr-reg-label">
                      Department<span className="hr-reg-req">*</span>
                    </label>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <Building2 size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-dept"
                      name="department"
                      type="text"
                      value={values.department}
                      onChange={handleFieldChange}
                      onBlur={handleFieldBlur}
                      placeholder="Select below or enter department"
                      maxLength={100}
                      className={`hr-reg-input ${
                        touched.department && errors.department ? "error" : ""
                      }`}
                    />
                  </div>
                  <div className="hr-reg-dept-chips">
                    {DEPARTMENT_SUGGESTIONS.map((dept) => (
                      <button
                        key={dept}
                        type="button"
                        className={`hr-reg-dept-chip ${
                          values.department === dept ? "active" : ""
                        }`}
                        onClick={() => {
                          const nextValues = { ...values, department: dept };
                          setValues(nextValues);
                          setTouched((prev) => ({ ...prev, department: true }));
                          setErrors((prev) => ({ ...prev, department: "" }));
                        }}
                      >
                        {dept}
                      </button>
                    ))}
                  </div>
                  {touched.department && errors.department && (
                    <span className="hr-reg-error">{errors.department}</span>
                  )}
                </div>
              </div>

              <div className="hr-reg-section-head">
                <h2 className="hr-reg-section-title">
                  <KeyRound size={16} />
                  2. Portal Login Credentials (Issued by HR)
                </h2>
                <span className="hr-reg-badge">Used at /login</span>
              </div>

              <div className="hr-reg-fields">
                <div className="hr-reg-field full">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-email" className="hr-reg-label">
                      Login Email ID<span className="hr-reg-req">*</span>
                    </label>
                    <button
                      type="button"
                      className="hr-reg-mini-btn"
                      onClick={handleSuggestEmail}
                    >
                      <Sparkles size={11} />
                      Suggest Email
                    </button>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <Mail size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-email"
                      name="email"
                      type="email"
                      autoComplete="off"
                      value={values.email}
                      onChange={handleFieldChange}
                      onBlur={handleFieldBlur}
                      placeholder="e.g. aarav.sharma@company.com"
                      maxLength={150}
                      className={`hr-reg-input ${
                        touched.email && errors.email ? "error" : ""
                      }`}
                    />
                  </div>
                  {touched.email && errors.email ? (
                    <span className="hr-reg-error">{errors.email}</span>
                  ) : (
                    <span className="hr-reg-hint">
                      The employee will enter this Email ID to sign in at Employee Login.
                    </span>
                  )}
                </div>

                <div className="hr-reg-field">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-password" className="hr-reg-label">
                      Initial Password<span className="hr-reg-req">*</span>
                    </label>
                    <button
                      type="button"
                      className="hr-reg-mini-btn"
                      onClick={handleGeneratePassword}
                    >
                      <Sparkles size={11} />
                      Generate Password
                    </button>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <KeyRound size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-password"
                      name="password"
                      type={showPassword ? "text" : "password"}
                      autoComplete="new-password"
                      value={values.password}
                      onChange={handleFieldChange}
                      onBlur={handleFieldBlur}
                      placeholder="Assign strong password"
                      maxLength={72}
                      className={`hr-reg-input has-toggle ${
                        touched.password && errors.password ? "error" : ""
                      }`}
                    />
                    <button
                      type="button"
                      className="hr-reg-eye-btn"
                      onClick={() => setShowPassword((v) => !v)}
                      aria-label={showPassword ? "Hide password" : "Show password"}
                    >
                      {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                    </button>
                  </div>
                  {touched.password && errors.password && (
                    <span className="hr-reg-error">{errors.password}</span>
                  )}
                </div>

                <div className="hr-reg-field">
                  <div className="hr-reg-label-row">
                    <label htmlFor="hr-emp-confirm" className="hr-reg-label">
                      Confirm Password<span className="hr-reg-req">*</span>
                    </label>
                  </div>
                  <div className="hr-reg-input-wrap">
                    <KeyRound size={15} className="hr-reg-input-icon" />
                    <input
                      id="hr-emp-confirm"
                      name="confirmPassword"
                      type={showConfirmPassword ? "text" : "password"}
                      autoComplete="new-password"
                      value={values.confirmPassword}
                      onChange={handleFieldChange}
                      onBlur={handleFieldBlur}
                      placeholder="Re-enter assigned password"
                      maxLength={72}
                      className={`hr-reg-input has-toggle ${
                        touched.confirmPassword && errors.confirmPassword ? "error" : ""
                      }`}
                    />
                    <button
                      type="button"
                      className="hr-reg-eye-btn"
                      onClick={() => setShowConfirmPassword((v) => !v)}
                      aria-label={
                        showConfirmPassword ? "Hide confirm password" : "Show confirm password"
                      }
                    >
                      {showConfirmPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                    </button>
                  </div>
                  {touched.confirmPassword && errors.confirmPassword && (
                    <span className="hr-reg-error">{errors.confirmPassword}</span>
                  )}
                </div>

                <div className="hr-reg-field full">
                  <div className="hr-reg-rules" aria-label="Password policy checklist">
                    {passwordChecks.map((rule) => (
                      <div
                        key={rule.id}
                        className={`hr-reg-rule ${rule.passed ? "ok" : ""}`}
                      >
                        <CheckCircle2 size={13} />
                        <span>{rule.label}</span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>

              <div className="hr-reg-actions">
                <button
                  type="submit"
                  className="hr-reg-submit"
                  disabled={submitting}
                >
                  <UserPlus size={16} />
                  {submitting
                    ? "Creating Employee Account..."
                    : "Create Employee & Issue Credentials"}
                </button>
                <button
                  type="button"
                  className="hr-reg-clear"
                  onClick={handleClear}
                  disabled={submitting}
                >
                  Clear Form
                </button>
              </div>
            </form>
          </section>

          <aside style={{ display: "grid", gap: 16 }}>
            {provisionedAccount ? (
              <section className="hr-reg-card" aria-label="Issued Login Credentials">
                <div className="hr-reg-section-head">
                  <h2 className="hr-reg-section-title">
                    <ShieldCheck size={16} />
                    Credential Handover Card
                  </h2>
                  <span className="hr-reg-badge">Saved to DB</span>
                </div>

                <p style={{ margin: "0 0 12px", fontSize: 12, color: "#5a6e65" }}>
                  Share these login credentials securely with the employee. They can sign in
                  immediately on the Employee Portal.
                </p>

                <div className="hr-reg-kv">
                  <div className="hr-reg-kv-item">
                    <span>Employee</span>
                    <strong>
                      {provisionedAccount.employeeName} ({provisionedAccount.employeeId})
                    </strong>
                  </div>
                  <div className="hr-reg-kv-item">
                    <span>Department</span>
                    <strong>{provisionedAccount.department}</strong>
                  </div>
                  <div className="hr-reg-kv-item">
                    <span>Login Email ID</span>
                    <strong>{provisionedAccount.email}</strong>
                  </div>
                  <div className="hr-reg-kv-item">
                    <span>Assigned Password</span>
                    <strong style={{ display: "inline-flex", alignItems: "center", gap: 6 }}>
                      {revealIssuedPassword
                        ? provisionedAccount.assignedPassword
                        : "••••••••••••"}
                      <button
                        type="button"
                        onClick={() => setRevealIssuedPassword((v) => !v)}
                        style={{
                          border: 0,
                          background: "transparent",
                          color: "#059669",
                          cursor: "pointer",
                          padding: 2,
                          display: "inline-flex",
                        }}
                        aria-label={
                          revealIssuedPassword ? "Hide assigned password" : "Reveal assigned password"
                        }
                      >
                        {revealIssuedPassword ? <EyeOff size={14} /> : <Eye size={14} />}
                      </button>
                    </strong>
                  </div>
                  <div className="hr-reg-kv-item">
                    <span>Employee Sign-In Route</span>
                    <strong>/login</strong>
                  </div>
                </div>

                <button
                  type="button"
                  className="hr-reg-copy-btn"
                  onClick={handleCopyCredentials}
                >
                  {copiedCreds ? <Check size={15} /> : <Copy size={15} />}
                  {copiedCreds
                    ? "Copied Onboarding Credentials"
                    : "Copy Email ID & Password for Employee"}
                </button>
              </section>
            ) : (
              <section className="hr-reg-card" aria-label="Live Onboarding Preview">
                <div className="hr-reg-section-head">
                  <h2 className="hr-reg-section-title">
                    <ShieldCheck size={16} />
                    Live Account Preview
                  </h2>
                  <span className="hr-reg-badge">Option 2: HR Only</span>
                </div>

                <div className="hr-reg-preview-row">
                  <div className="hr-reg-avatar">
                    {(values.employeeName.trim() || "NE")
                      .split(/\s+/)
                      .slice(0, 2)
                      .map((part) => part[0]?.toUpperCase() || "")
                      .join("")}
                  </div>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 15, color: "#162e26" }}>
                      {values.employeeName.trim() || "New Employee Name"}
                    </div>
                    <div style={{ fontSize: 12, color: "#6b7f76" }}>
                      {values.designation.trim() || "Employee"} •{" "}
                      {values.department.trim() || "Department"}
                    </div>
                  </div>
                </div>

                <div className="hr-reg-kv">
                  <div className="hr-reg-kv-item">
                    <span>Employee ID</span>
                    <strong>{values.employeeId.trim() || "—"}</strong>
                  </div>
                  <div className="hr-reg-kv-item">
                    <span>Login Email ID</span>
                    <strong>{values.email.trim().toLowerCase() || "—"}</strong>
                  </div>
                  <div className="hr-reg-kv-item">
                    <span>Phone</span>
                    <strong>{values.phoneNumber.trim() || "—"}</strong>
                  </div>
                  <div className="hr-reg-kv-item">
                    <span>Login Password</span>
                    <strong>
                      {values.password
                        ? `${values.password.length} chars configured`
                        : "Not assigned yet"}
                    </strong>
                  </div>
                </div>
              </section>
            )}

            <section className="hr-reg-card">
              <div className="hr-reg-section-head" style={{ marginBottom: 10 }}>
                <h2 className="hr-reg-section-title">HR Provisioning Workflow</h2>
              </div>
              <div style={{ display: "grid", gap: 8, fontSize: 12, color: "#466057" }}>
                <div>1. HR creates the profile and assigns a corporate Email ID & Password.</div>
                <div>2. Credentials are hashed with BCrypt and saved in MySQL (`employees`).</div>
                <div>3. Employee signs in at <strong>/login</strong> using the issued Email & Password.</div>
                <div>4. Camera verification + GPS Check-In activates on their dashboard.</div>
              </div>
            </section>
          </aside>
        </div>

        <section className="hr-reg-card">
          <div className="hr-reg-section-head">
            <h2 className="hr-reg-section-title">Recently Registered Employees</h2>
            <span className="hr-reg-badge">{recentDirectory.length} Provisioned</span>
          </div>

          {recentDirectory.length === 0 ? (
            <p style={{ margin: 0, fontSize: 13, color: "#6b7f76" }}>
              No employees registered from this browser yet. Newly created employees will
              appear here with quick profile access.
            </p>
          ) : (
            <div style={{ overflowX: "auto" }}>
              <table className="hr-reg-table">
                <thead>
                  <tr>
                    <th>Employee ID</th>
                    <th>Employee Name</th>
                    <th>Department</th>
                    <th>Assigned Login Email</th>
                    <th>Created</th>
                    <th>Profile</th>
                  </tr>
                </thead>
                <tbody>
                  {recentDirectory.map((emp) => (
                    <tr key={emp.employeeId}>
                      <td>
                        <strong>{emp.employeeId}</strong>
                      </td>
                      <td>{emp.employeeName}</td>
                      <td>{emp.department}</td>
                      <td>{emp.email}</td>
                      <td>
                        {emp.createdAt
                          ? new Date(emp.createdAt).toLocaleString([], {
                              dateStyle: "medium",
                              timeStyle: "short",
                            })
                          : "—"}
                      </td>
                      <td>
                        <button
                          type="button"
                          onClick={() =>
                            navigate(`/hr/employees/${encodeURIComponent(emp.employeeId)}`, {
                              state: { employee: emp },
                            })
                          }
                          style={{
                            border: "1px solid #cfe2d6",
                            background: "#edf5ef",
                            color: "#065f46",
                            borderRadius: 7,
                            padding: "5px 10px",
                            fontSize: 12,
                            fontWeight: 700,
                            cursor: "pointer",
                          }}
                        >
                          View Profile →
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </HRWorkspaceShell>
  );
}
