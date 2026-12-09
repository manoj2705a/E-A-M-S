import api from "./api";

const employeeApi = {
  getEmployees: (params = {}) => api.get("/api/hr/employees", { params }),

  getEmployee: (employeeId) =>
    api.get(`/api/hr/employees/${encodeURIComponent(employeeId)}`),

  getEmployeeAttendance: (employeeId, params = {}) =>
    api.get(
      `/api/hr/employees/${encodeURIComponent(employeeId)}/attendance`,
      { params }
    ),

  updateEmployeeStatus: (employeeId, active) =>
    api.patch(
      `/api/employees/${encodeURIComponent(employeeId)}/status`,
      { active }
    ),
};

export default employeeApi;
export { employeeApi };
