import api from "./api";

const attendanceApi = {
  getHRReports: (params = {}) =>
    api.get("/api/hr/attendance/reports", { params }),

  getEmployeeAttendance: (employeeId, params = {}) =>
    api.get(
      `/api/hr/employees/${encodeURIComponent(employeeId)}/attendance`,
      { params }
    ),

  getDailyAttendance: (params = {}) =>
    api.get("/api/attendance/daily", { params }),

  getMonthlyAttendance: (params = {}) =>
    api.get("/api/attendance/monthly", { params }),
};

export default attendanceApi;
export { attendanceApi };
