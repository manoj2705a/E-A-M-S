import api from "./api";

export async function fetchMyProfile() {
  const { data } = await api.get("/api/employees/profile");
  return data?.employee || null;
}

export async function fetchHrEmployees({ search, department, role, enabled, page = 0, size = 20 } = {}) {
  const params = { page, size };
  if (search) params.search = search;
  if (department) params.department = department;
  if (role) params.role = role;
  if (typeof enabled === "boolean") params.enabled = enabled;

  const { data } = await api.get("/api/hr/employees", { params });
  return data;
}

export async function fetchAllHrEmployees({ enabled = true, maxPages = 10 } = {}) {
  const allEmployees = [];
  let page = 0;

  while (page < maxPages) {
    const response = await fetchHrEmployees({
      ...(typeof enabled === "boolean" ? { enabled } : {}),
      page,
      size: 100,
    });
    if (Array.isArray(response?.employees)) {
      allEmployees.push(...response.employees);
    }
    if (!response?.hasNext) {
      break;
    }
    page += 1;
  }

  return allEmployees;
}

export async function fetchHrEmployeeById(employeeId) {
  const id = encodeURIComponent(String(employeeId || "").trim());
  const { data } = await api.get(`/api/hr/employees/${id}`);
  return data?.employee || null;
}

export async function fetchHrEmployeeAttendance(
  employeeId,
  { fromDate, toDate, punchType } = {}
) {
  const id = encodeURIComponent(String(employeeId || "").trim());
  const params = {};
  if (fromDate) params.fromDate = fromDate;
  if (toDate) params.toDate = toDate;
  if (punchType) params.punchType = punchType;

  const { data } = await api.get(`/api/hr/employees/${id}/attendance`, { params });
  return data;
}

export async function updateEmployeeActiveStatus(employeeId, active) {
  const id = encodeURIComponent(String(employeeId || "").trim());
  const { data } = await api.patch(`/api/employees/${id}/status`, {
    active: Boolean(active),
  });
  return data;
}

const employeeApi = {
  getEmployees: (params = {}) => api.get("/api/hr/employees", { params }),
  getEmployee: (employeeId) =>
    api.get(`/api/hr/employees/${encodeURIComponent(employeeId)}`),
  getEmployeeAttendance: (employeeId, params = {}) =>
    api.get(`/api/hr/employees/${encodeURIComponent(employeeId)}/attendance`, { params }),
  updateEmployeeStatus: (employeeId, active) =>
    api.patch(`/api/employees/${encodeURIComponent(employeeId)}/status`, { active }),
  fetchMyProfile,
  fetchHrEmployees,
  fetchAllHrEmployees,
  fetchHrEmployeeById,
  fetchHrEmployeeAttendance,
  updateEmployeeActiveStatus,
};

export { employeeApi };
export default employeeApi;
