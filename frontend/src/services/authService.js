import api from "./api";

const TOKEN_KEY = "eams_access_token";
const USER_KEY = "eams_user";
const ROLE_KEY = "eams_role";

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
  window.dispatchEvent(new Event("eams:auth-changed"));
  return { ...data, employee: normalizedEmployee };
}

async function authenticate(email, password, expectedRole) {
  if (!email?.trim() || !password) {
    throw new Error("Enter your email and password.");
  }

  const { data } = await api.post("/api/auth/login", {
    email: email.trim(),
    password,
  });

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
  const { data } = await api.post("/api/auth/register", employeeData);
  if (data?.success === false) {
    throw new Error(data?.message || "Employee registration failed.");
  }
  return data;
}

export function clearAuthSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
  localStorage.removeItem(ROLE_KEY);
  window.dispatchEvent(new Event("eams:auth-changed"));
}

export async function logout() {
  try {
    if (localStorage.getItem(TOKEN_KEY)) {
      await api.post("/api/auth/logout");
    }
  } finally {
    clearAuthSession();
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
