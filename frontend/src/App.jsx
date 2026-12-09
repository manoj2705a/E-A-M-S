
import { Navigate, Route, Routes } from "react-router-dom";

import EmployeeLayout from "./layouts/EmployeeLayout";
import HRLayout from "./layouts/HRLayout";
import ProtectedRoute from "./components/ProtectedRoute";

import EmployeeLogin from "./pages/auth/EmployeeLogin";
import HRLogin from "./pages/auth/HRLogin";
import EmployeeRegistration from "./pages/hr/EmployeeRegistration";
import EmployeeSelfRegistration from "./pages/employee/EmployeeRegistration";

import EmployeeAttendance from "./pages/employee/EmployeeAttendance";
import EmployeeDashboard from "./pages/employee/EmployeeDashboard";
import EmployeeProfile from "./pages/employee/EmployeeProfile";

import HRDashboard from "./pages/hr/HRDashboard";
import AccessManagement from "./pages/hr/AccessManagement";
import AttendanceMonitoring from "./pages/hr/AttendanceMonitoring";
import AttendanceReports from "./pages/hr/AttendanceReports";
import EmployeeManagement from "./pages/hr/EmployeeManagement";

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Navigate to="/login" replace />} />

      <Route path="/login" element={<EmployeeLogin />} />
      <Route path="/hr/login" element={<HRLogin />} />

      <Route
        path="/employee/register"
        element={<EmployeeSelfRegistration />}
      />

      {/* TEMPORARY PREVIEW - REMOVE AFTER TESTING */}
      <Route path="/hr-preview" element={<HRDashboard />} />

      {/* EMPLOYEE ROUTES */}
      <Route element={<ProtectedRoute allowedRoles={["EMPLOYEE"]} />}>
        <Route path="/employee" element={<EmployeeLayout />}>
          <Route index element={<Navigate to="dashboard" replace />} />
          <Route path="dashboard" element={<EmployeeDashboard />} />
          <Route path="attendance" element={<EmployeeAttendance />} />
          <Route
            path="profile"
            element={<EmployeeProfile viewMode="employee" />}
          />
        </Route>
      </Route>

      {/* HR ROUTES */}
      <Route element={<ProtectedRoute allowedRoles={["HR"]} />}>
        <Route path="/hr" element={<HRLayout />}>
          <Route index element={<Navigate to="dashboard" replace />} />
          <Route path="dashboard" element={<HRDashboard />} />
          <Route path="register" element={<EmployeeRegistration />} />
          <Route path="employees" element={<EmployeeManagement />} />
          <Route
            path="employees/:employeeId"
            element={<EmployeeProfile viewMode="hr" />}
          />
          <Route path="monitoring" element={<AttendanceMonitoring />} />
          <Route path="reports" element={<AttendanceReports />} />
          <Route path="access" element={<AccessManagement />} />
        </Route>
      </Route>

      <Route path="*" element={<Navigate to="/login" replace />} />
    </Routes>
  );
}
