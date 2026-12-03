import api from "./api";

// The uploaded Spring Boot source contains AuthService/Login DTOs,
// but no REST AuthController was present. This assumes POST /api/auth/login
// is exposed by the backend team.
export async function loginEmployee(email, password) {
  const { data } = await api.post("/api/auth/login", { email, password });
  if (!data?.success || !data?.accessToken) {
    throw new Error(data?.message || "Login failed. Check your credentials.");
  }
  localStorage.setItem("eams_access_token", data.accessToken);
  localStorage.setItem("eams_user", JSON.stringify(data.employee || {}));
  localStorage.setItem("eams_role", "EMPLOYEE");
  return data;
}

export async function loginHR(email, password) {
  // A dedicated HR authentication endpoint/role is not present in the
  // uploaded backend. Do not pretend an employee login is HR authorization.
  throw new Error("HR login API and HR role authorization are not available in the current backend yet. Ask your backend team to provide an HR login endpoint.");
}

export function logout() {
  localStorage.removeItem("eams_access_token");
  localStorage.removeItem("eams_user");
  localStorage.removeItem("eams_role");
}
