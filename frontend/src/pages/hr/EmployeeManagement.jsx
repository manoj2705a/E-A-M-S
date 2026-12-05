
import React, { useEffect, useMemo, useState } from "react";
import {
  Search,
  Users,
  User,
  Mail,
  Phone,
  Building2,
  X,
  RefreshCw,
  AlertCircle,
  Eye,
  Briefcase,
} from "lucide-react";
import api from "../../services/api";
import "./EmployeeManagement.css";

function getEmployeeList(data) {
  if (Array.isArray(data)) return data;
  if (Array.isArray(data?.employees)) return data.employees;
  if (Array.isArray(data?.data)) return data.data;
  if (Array.isArray(data?.data?.employees)) return data.data.employees;
  return [];
}

function getEmployeeStatus(employee) {
  if (employee.status) return String(employee.status);

  if (employee.active === true) return "Active";
  if (employee.active === false) return "Inactive";

  return "Unknown";
}

function EmployeeManagement() {
  const [employees, setEmployees] = useState([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [departmentFilter, setDepartmentFilter] = useState("All");
  const [statusFilter, setStatusFilter] = useState("All");
  const [selectedEmployee, setSelectedEmployee] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const fetchEmployees = async () => {
    try {
      setLoading(true);
      setError("");

      const response = await api.get("/api/hr/employees");

      setEmployees(getEmployeeList(response.data));
    } catch (err) {
      console.error("Employee loading error:", err);

      setError(
        err.response?.data?.message ||
          "Unable to load employee records. Please try again."
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchEmployees();
  }, []);

  const departments = useMemo(() => {
    const departmentNames = employees
      .map((employee) => employee.department)
      .filter(Boolean);

    return ["All", ...new Set(departmentNames)];
  }, [employees]);

  const filteredEmployees = useMemo(() => {
    return employees.filter((employee) => {
      const name = employee.employeeName || employee.name || "";
      const id = employee.employeeId || employee.id || "";
      const email = employee.email || "";
      const department = employee.department || "";
      const status = getEmployeeStatus(employee);

      const search = searchTerm.trim().toLowerCase();

      const matchesSearch =
        String(name).toLowerCase().includes(search) ||
        String(id).toLowerCase().includes(search) ||
        String(email).toLowerCase().includes(search);

      const matchesDepartment =
        departmentFilter === "All" ||
        department === departmentFilter;

      const matchesStatus =
        statusFilter === "All" ||
        status.toLowerCase() === statusFilter.toLowerCase();

      return (
        matchesSearch &&
        matchesDepartment &&
        matchesStatus
      );
    });
  }, [employees, searchTerm, departmentFilter, statusFilter]);

  const activeCount = employees.filter(
    (employee) =>
      getEmployeeStatus(employee).toLowerCase() === "active"
  ).length;

  const inactiveCount = employees.filter(
    (employee) =>
      getEmployeeStatus(employee).toLowerCase() === "inactive"
  ).length;

  const displayName = (employee) =>
    employee.employeeName || employee.name || "Name unavailable";

  const displayId = (employee) =>
    employee.employeeId || employee.id || "Not available";

  const displayEmail = (employee) =>
    employee.email || "Not available";

  const displayPhone = (employee) =>
    employee.phoneNumber || employee.phone || "Not available";

  const displayDepartment = (employee) =>
    employee.department || "Not available";

  const displayDesignation = (employee) =>
    employee.designation || employee.jobTitle || "Not available";

  const closeDetails = () => {
    setSelectedEmployee(null);
  };

  return (
    <main className="employee-management-page">
      <div className="employee-management-header">
        <div>
          <h1>Employee Management</h1>
          <p>View and manage employee information</p>
        </div>

        <button
          type="button"
          className="employee-refresh-button"
          onClick={fetchEmployees}
          disabled={loading}
        >
          <RefreshCw size={17} />
          Refresh
        </button>
      </div>

      <section className="employee-stat-grid">
        <article className="employee-stat-card">
          <div className="employee-stat-icon total">
            <Users size={23} />
          </div>

          <div>
            <p>Total Employees</p>
            <h2>{employees.length}</h2>
          </div>
        </article>

        <article className="employee-stat-card">
          <div className="employee-stat-icon active">
            <User size={23} />
          </div>

          <div>
            <p>Active Employees</p>
            <h2>{activeCount}</h2>
          </div>
        </article>

        <article className="employee-stat-card">
          <div className="employee-stat-icon inactive">
            <User size={23} />
          </div>

          <div>
            <p>Inactive Employees</p>
            <h2>{inactiveCount}</h2>
          </div>
        </article>
      </section>

      <section className="employee-list-section">
        <div className="employee-list-heading">
          <div>
            <h2>Employee Directory</h2>
            <p>Search and filter employee records</p>
          </div>

          <span className="employee-result-count">
            {filteredEmployees.length} employees
          </span>
        </div>

        <div className="employee-filter-row">
          <div className="employee-search-box">
            <Search size={19} />

            <input
              type="text"
              placeholder="Search name, employee ID, or email"
              value={searchTerm}
              onChange={(event) => setSearchTerm(event.target.value)}
            />
          </div>

          <select
            value={departmentFilter}
            onChange={(event) =>
              setDepartmentFilter(event.target.value)
            }
            aria-label="Filter by department"
          >
            {departments.map((department) => (
              <option key={department} value={department}>
                {department === "All"
                  ? "All Departments"
                  : department}
              </option>
            ))}
          </select>

          <select
            value={statusFilter}
            onChange={(event) => setStatusFilter(event.target.value)}
            aria-label="Filter by employee status"
          >
            <option value="All">All Statuses</option>
            <option value="Active">Active</option>
            <option value="Inactive">Inactive</option>
          </select>
        </div>

        {loading && (
          <div className="employee-message">
            <RefreshCw
              size={22}
              className="employee-loading-icon"
            />
            <p>Loading employees...</p>
          </div>
        )}

        {!loading && error && (
          <div className="employee-message employee-error">
            <AlertCircle size={23} />
            <p>{error}</p>

            <button type="button" onClick={fetchEmployees}>
              Try Again
            </button>
          </div>
        )}

        {!loading && !error && filteredEmployees.length === 0 && (
          <div className="employee-message">
            <Users size={27} />

            <p>
              {employees.length === 0
                ? "No employee records are available."
                : "No employees match your search or filters."}
            </p>
          </div>
        )}

        {!loading && !error && filteredEmployees.length > 0 && (
          <div className="employee-table-wrapper">
            <table className="employee-table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Employee ID</th>
                  <th>Email</th>
                  <th>Department</th>
                  <th>Status</th>
                  <th>Action</th>
                </tr>
              </thead>

              <tbody>
                {filteredEmployees.map((employee, index) => {
                  const status = getEmployeeStatus(employee);
                  const employeeKey =
                    employee.employeeId || employee.id || index;

                  return (
                    <tr key={employeeKey}>
                      <td>
                        <div className="employee-name-cell">
                          <div className="employee-avatar">
                            {displayName(employee)
                              .charAt(0)
                              .toUpperCase()}
                          </div>

                          <span>{displayName(employee)}</span>
                        </div>
                      </td>

                      <td>{displayId(employee)}</td>
                      <td>{displayEmail(employee)}</td>
                      <td>{displayDepartment(employee)}</td>

                      <td>
                        <span
                          className={`employee-status ${
                            status.toLowerCase() === "active"
                              ? "is-active"
                              : status.toLowerCase() === "inactive"
                                ? "is-inactive"
                                : "is-unknown"
                          }`}
                        >
                          {status}
                        </span>
                      </td>

                      <td>
                        <button
                          type="button"
                          className="employee-view-button"
                          onClick={() =>
                            setSelectedEmployee(employee)
                          }
                        >
                          <Eye size={17} />
                          View
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {selectedEmployee && (
        <div
          className="employee-modal-overlay"
          onClick={closeDetails}
          role="presentation"
        >
          <section
            className="employee-details-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="employee-details-title"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="employee-modal-header">
              <div>
                <h2 id="employee-details-title">
                  Employee Details
                </h2>
                <p>Employee information</p>
              </div>

              <button
                type="button"
                className="employee-modal-close"
                onClick={closeDetails}
                aria-label="Close employee details"
              >
                <X size={22} />
              </button>
            </div>

            <div className="employee-modal-profile">
              <div className="employee-modal-avatar">
                {displayName(selectedEmployee)
                  .charAt(0)
                  .toUpperCase()}
              </div>

              <h3>{displayName(selectedEmployee)}</h3>
              <p>{displayDesignation(selectedEmployee)}</p>
            </div>

            <div className="employee-detail-list">
              <div>
                <User size={19} />
                <span>Employee ID</span>
                <strong>{displayId(selectedEmployee)}</strong>
              </div>

              <div>
                <Mail size={19} />
                <span>Email</span>
                <strong>{displayEmail(selectedEmployee)}</strong>
              </div>

              <div>
                <Phone size={19} />
                <span>Phone</span>
                <strong>{displayPhone(selectedEmployee)}</strong>
              </div>

              <div>
                <Building2 size={19} />
                <span>Department</span>
                <strong>{displayDepartment(selectedEmployee)}</strong>
              </div>

              <div>
                <Briefcase size={19} />
                <span>Designation</span>
                <strong>{displayDesignation(selectedEmployee)}</strong>
              </div>

              <div>
                <Users size={19} />
                <span>Status</span>
                <strong>{getEmployeeStatus(selectedEmployee)}</strong>
              </div>
            </div>

            <button
              type="button"
              className="employee-modal-done"
              onClick={closeDetails}
            >
              Close
            </button>
          </section>
        </div>
      )}
    </main>
  );
}

export default EmployeeManagement;
