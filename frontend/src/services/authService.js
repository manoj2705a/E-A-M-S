import api from "./api";
import { extractApiErrorMessage } from "./attendanceApi";

const TOKEN_KEY = "eams_access_token";
const USER_KEY = "eams_user";
const ROLE_KEY = "eams_role";
const LEGACY_TODAY_KEY = "eams_employee_attendance_today";

function normalizeRole(value) {
  return String(value || "").replace(/^ROLE_/, "").toUpperCase();
}

function saveSession(data) {
  const employee = data?.employee;
  if (!data?.accessToken || !employee) {
    throw new Error(data?.message || "The server returned an incomplete login response.");
  }

  const role = normalizeRole(employee.role);
  if (!["HR", "EMPLOYEE"].includes(role)) {
    throw new Error("The account has no supported HR or Employee role.");
  }

  const normalizedEmployee = { ...employee, role };
  localStorage.setItem(TOKEN_KEY, data.accessToken);
  localStorage.setItem(USER_KEY, JSON.stringify(normalizedEmployee));
  localStorage.setItem(ROLE_KEY, role);
  localStorage.removeItem(LEGACY_TODAY_KEY);
  window.dispatchEvent(new Event("eams:auth-changed"));
  window.dispatchEvent(new Event("eams:attendance-updated"));
  return { ...data, employee: normalizedEmployee };
}

async function authenticate(email, password, expectedRole) {
  if (!email?.trim() || !password) {
    throw new Error("Enter your email and password.");
  }

  let data;
  try {
    ({ data } = await api.post("/api/auth/login", {
      email: email.trim(),
      password,
    }));
  } catch (err) {
    throw new Error(extractApiErrorMessage(err, "Login failed. Check your credentials."));
  }

  const result = saveSession(data);
  if (result.employee.role !== expectedRole) {
    clearAuthSession();
    throw new Error(
      result.employee.role === "HR"
        ? "This is an HR account. Please use HR login."
        : "This is an Employee account. Please use Employee login."
    );
  }
  return result;
}

export function loginEmployee(email, password) {
  return authenticate(email, password, "EMPLOYEE");
}

export function loginHR(email, password) {
  return authenticate(email, password, "HR");
}

export async function registerEmployee(employeeData) {
  let data;
  try {
    ({ data } = await api.post("/api/auth/register", employeeData));
  } catch (err) {
    throw new Error(extractApiErrorMessage(err, "Employee registration failed."));
  }

  if (data?.success === false) {
    throw new Error(data?.message || "Employee registration failed.");
  }
  return data;
}

export function clearAuthSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
  localStorage.removeItem(ROLE_KEY);
  localStorage.removeItem(LEGACY_TODAY_KEY);
  window.dispatchEvent(new Event("eams:auth-changed"));
  window.dispatchEvent(new Event("eams:attendance-updated"));
}

export async function logout() {
  const token = localStorage.getItem(TOKEN_KEY);
  clearAuthSession();
  if (token) {
    try {
      await api.post("/api/auth/logout", null, {
        headers: { Authorization: `Bearer ${token}` },
      });
    } catch {
      // Session is already cleared locally
    }
  }
}

export function getStoredUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || "null");
  } catch {
    clearAuthSession();
    return null;
  }
}

export function getStoredRole() {
  return normalizeRole(localStorage.getItem(ROLE_KEY) || getStoredUser()?.role);
}

export function isAuthenticated() {
  return Boolean(localStorage.getItem(TOKEN_KEY));
}
