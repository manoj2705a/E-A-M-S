import { useCallback, useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import {
  Search,
  Users,
  User,
  UserPlus,
  Mail,
  Phone,
  Building2,
  X,
  RefreshCw,
  AlertCircle,
  Eye,
  Briefcase,
  ChevronLeft,
  ChevronRight,
  ShieldCheck,
  ShieldAlert,
  ArrowUpRight,
} from "lucide-react";
import api from "../../services/api";
import HRWorkspaceShell from "./HRWorkspaceShell";
import "./EmployeeManagement.css";

const PAGE_SIZE = 10;

function getEmployeeStatus(employee) {
  if (typeof employee?.enabled === "boolean") {
    return employee.enabled ? "Active" : "Inactive";
  }
  if (typeof employee?.active === "boolean") {
    return employee.active ? "Active" : "Inactive";
  }
  return "Unknown";
}

function getErrorMessage(error) {
  return (
    error.response?.data?.message ||
    error.message ||
    "Unable to complete the employee request."
  );
}

function EmployeeManagement() {
  const [employees, setEmployees] = useState([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [departmentFilter, setDepartmentFilter] = useState("All");
  const [statusFilter, setStatusFilter] = useState("All");
  const [selectedEmployee, setSelectedEmployee] = useState(null);

  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);

  const [loading, setLoading] = useState(true);
  const [updatingId, setUpdatingId] = useState("");
  const [error, setError] = useState("");
  const [actionError, setActionError] = useState("");

  const fetchEmployees = useCallback(
    async (requestedPage = page) => {
      try {
        setLoading(true);
        setError("");

        const params = {
          page: requestedPage,
          size: PAGE_SIZE,
        };

        if (searchTerm.trim()) params.search = searchTerm.trim();
        if (departmentFilter !== "All") {
          params.department = departmentFilter;
        }
        if (statusFilter !== "All") {
          params.enabled = statusFilter === "Active";
        }

        const response = await api.get("/api/hr/employees", { params });
        const data = response.data;

        if (data?.success === false) {
          throw new Error(data.message || "Unable to load employees.");
        }

        setEmployees(Array.isArray(data?.employees) ? data.employees : []);
        setPage(Number(data?.page ?? requestedPage));
        setTotalPages(Number(data?.totalPages ?? 0));
        setTotalElements(Number(data?.totalElements ?? 0));
      } catch (requestError) {
        setEmployees([]);
        setTotalPages(0);
        setTotalElements(0);
        setError(getErrorMessage(requestError));
      } finally {
        setLoading(false);
      }
    },
    [page, searchTerm, departmentFilter, statusFilter]
  );

  useEffect(() => {
    setPage(0);
  }, [searchTerm, departmentFilter, statusFilter]);

  useEffect(() => {
    fetchEmployees(page);
  }, [fetchEmployees, page]);

  const departments = useMemo(() => {
    // The HR API supports department filtering. This list is based on
    // departments present in the currently loaded page.
    return [
      "All",
      ...new Set(
        employees
          .map((employee) => employee.department)
          .filter(Boolean)
      ),
    ];
  }, [employees]);

  const activeCount = employees.filter(
    (employee) => getEmployeeStatus(employee) === "Active"
  ).length;
  const inactiveCount = employees.filter(
    (employee) => getEmployeeStatus(employee) === "Inactive"
  ).length;

  const displayName = (employee) =>
    employee.employeeName || employee.name || "Name unavailable";
  const displayId = (employee) =>
    employee.employeeId || employee.id || "Not available";
  const displayEmail = (employee) => employee.email || "Not available";
  const displayPhone = (employee) =>
    employee.phoneNumber || employee.phone || "Not available";
  const displayDepartment = (employee) =>
    employee.department || "Not available";
  const displayDesignation = (employee) =>
    employee.designation || employee.jobTitle || "Not provided";

  const updateEmployeeStatus = async (employee) => {
    const employeeId = employee.employeeId;
    if (!employeeId) {
      setActionError("This employee record does not contain an employee ID.");
      return;
    }

    const currentEnabled =
      typeof employee.enabled === "boolean"
        ? employee.enabled
        : employee.active === true;
    const nextEnabled = !currentEnabled;
    const actionLabel = nextEnabled ? "enable" : "disable";

    if (
      !window.confirm(
        `Are you sure you want to ${actionLabel} ${displayName(employee)}'s account?`
      )
    ) {
      return;
    }

    try {
      setUpdatingId(employeeId);
      setActionError("");

      await api.patch(
        `/api/employees/${encodeURIComponent(employeeId)}/status`,
        { active: nextEnabled }
      );

      // Reload the current page so the UI uses the latest backend state.
      await fetchEmployees(page);

      if (selectedEmployee?.employeeId === employeeId) {
        setSelectedEmployee((current) =>
          current
            ? {
                ...current,
                enabled: nextEnabled,
                active: nextEnabled,
              }
            : current
        );
      }
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setUpdatingId("");
    }
  };

  const closeDetails = () => setSelectedEmployee(null);

  return (
    <HRWorkspaceShell role="HR">
    <main className="employee-management-page">
      <style>{`
        .employee-pagination {
          display: flex;
          justify-content: space-between;
          align-items: center;
          gap: 12px;
          padding: 14px 0 2px;
          color: #71847b;
          font-size: 13px;
        }
        .employee-pagination-actions {
          display: flex;
          gap: 8px;
        }
        .employee-pagination button,
        .employee-status-action {
          display: inline-flex;
          align-items: center;
          justify-content: center;
          gap: 6px;
          border: 1px solid #d5e2da;
          border-radius: 7px;
          padding: 7px 10px;
          background: #fff;
          color: #205b46;
          font-weight: 600;
          cursor: pointer;
        }
        .employee-pagination button:disabled,
        .employee-status-action:disabled {
          opacity: .5;
          cursor: not-allowed;
        }
        .employee-status-action.disable {
          color: #b42318;
          border-color: #f1c6c2;
        }
        .employee-status-action.enable {
          color: #167044;
          border-color: #b9dfc9;
        }
        .employee-action-cell {
          display: flex;
          flex-wrap: wrap;
          gap: 6px;
        }
        .employee-action-error {
          margin: 12px 0;
          padding: 10px 12px;
          border-radius: 8px;
          color: #9f1239;
          background: #fff1f2;
        }
        @media (max-width: 600px) {
          .employee-pagination { align-items: flex-start; flex-direction: column; }
        }
      `}</style>

      <div className="employee-management-header">
        <div>
          <p className="eams-eyebrow">HR EMPLOYEE DIRECTORY</p>
          <h1>Employee Management</h1>
          <p>View employee profiles, credentials, and manage account status.</p>
        </div>

        <div style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap" }}>
          <button
            type="button"
            className="employee-refresh-button"
            onClick={() => fetchEmployees(page)}
            disabled={loading}
          >
            <RefreshCw size={17} />
            Refresh
          </button>
          <Link to="/hr/register" className="employee-register-link">
            <UserPlus size={16} />
            Register Employee
          </Link>
        </div>
      </div>

      <section className="employee-stat-grid">
        <article className="employee-stat-card">
          <div className="employee-stat-icon total"><Users size={23} /></div>
          <div><p>Employees on this page</p><h2>{employees.length}</h2></div>
        </article>
        <article className="employee-stat-card">
          <div className="employee-stat-icon active"><ShieldCheck size={23} /></div>
          <div><p>Active on this page</p><h2>{activeCount}</h2></div>
        </article>
        <article className="employee-stat-card">
          <div className="employee-stat-icon inactive"><ShieldAlert size={23} /></div>
          <div><p>Inactive on this page</p><h2>{inactiveCount}</h2></div>
        </article>
      </section>

      <section className="employee-list-section">
        <div className="employee-list-heading">
          <div>
            <h2>Employee Directory</h2>
            <p>Search and filter employee records</p>
          </div>
          <span className="employee-result-count">{totalElements} employees</span>
        </div>

        <div className="employee-filter-row">
          <div className="employee-search-box">
            <Search size={19} />
            <input
              type="search"
              placeholder="Search name, employee ID, or email"
              value={searchTerm}
              onChange={(event) => setSearchTerm(event.target.value)}
            />
          </div>

          <select
            value={departmentFilter}
            onChange={(event) => setDepartmentFilter(event.target.value)}
            aria-label="Filter by department"
          >
            {departments.map((department) => (
              <option key={department} value={department}>
                {department === "All" ? "All Departments" : department}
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

        {actionError && (
          <div className="employee-action-error" role="alert">
            {actionError}
            <button type="button" onClick={() => setActionError("")}>Dismiss</button>
          </div>
        )}

        {loading && (
          <div className="employee-message">
            <RefreshCw size={22} className="employee-loading-icon" />
            <p>Loading employees...</p>
          </div>
        )}

        {!loading && error && (
          <div className="employee-message employee-error" role="alert">
            <AlertCircle size={23} />
            <p>{error}</p>
            <button type="button" onClick={() => fetchEmployees(page)}>Try Again</button>
          </div>
        )}

        {!loading && !error && employees.length === 0 && (
          <div className="employee-message">
            <Users size={27} />
            <p>No employees match your search or filters.</p>
          </div>
        )}

        {!loading && !error && employees.length > 0 && (
          <div className="employee-table-wrapper">
            <table className="employee-table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Employee ID</th>
                  <th>Email</th>
                  <th>Department</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {employees.map((employee, index) => {
                  const status = getEmployeeStatus(employee);
                  const employeeId = employee.employeeId;
                  const isUpdating = updatingId === employeeId;

                  return (
                    <tr key={employeeId || index}>
                      <td>
                        <div className="employee-name-cell">
                          <div className="employee-avatar">
                            {displayName(employee).charAt(0).toUpperCase()}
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
                            status === "Active"
                              ? "is-active"
                              : status === "Inactive"
                                ? "is-inactive"
                                : "is-unknown"
                          }`}
                        >
                          {status}
                        </span>
                      </td>
                      <td>
                        <div className="employee-action-cell">
                          {employeeId && (
                            <Link
                              to={`/hr/employees/${encodeURIComponent(String(employeeId))}`}
                              className="employee-profile-link"
                            >
                              Full Profile <ArrowUpRight size={14} />
                            </Link>
                          )}
                          <button
                            type="button"
                            className="employee-view-button"
                            onClick={() => setSelectedEmployee(employee)}
                          >
                            <Eye size={16} /> Quick View
                          </button>
                          <button
                            type="button"
                            className={`employee-status-action ${
                              status === "Active" ? "disable" : "enable"
                            }`}
                            disabled={isUpdating || status === "Unknown"}
                            onClick={() => updateEmployeeStatus(employee)}
                          >
                            {isUpdating ? "Updating..." : status === "Active" ? "Disable" : "Enable"}
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        <div className="employee-pagination">
          <span>
            Showing {employees.length} of {totalElements} employees · Page{" "}
            {totalPages === 0 ? 0 : page + 1} of {totalPages}
          </span>
          <div className="employee-pagination-actions">
            <button
              type="button"
              disabled={loading || page <= 0}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              <ChevronLeft size={16} /> Previous
            </button>
            <button
              type="button"
              disabled={loading || totalPages === 0 || page + 1 >= totalPages}
              onClick={() => setPage((current) => current + 1)}
            >
              Next <ChevronRight size={16} />
            </button>
          </div>
        </div>
      </section>

      {selectedEmployee && (
        <div className="employee-modal-overlay" onClick={closeDetails} role="presentation">
          <section
            className="employee-details-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="employee-details-title"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="employee-modal-header">
              <div>
                <h2 id="employee-details-title">Employee Details</h2>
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
                {displayName(selectedEmployee).charAt(0).toUpperCase()}
              </div>
              <h3>{displayName(selectedEmployee)}</h3>
              <p>{displayDesignation(selectedEmployee)}</p>
            </div>

            <div className="employee-detail-list">
              <div><User size={19} /><span>Employee ID</span><strong>{displayId(selectedEmployee)}</strong></div>
              <div><Mail size={19} /><span>Email</span><strong>{displayEmail(selectedEmployee)}</strong></div>
              <div><Phone size={19} /><span>Phone</span><strong>{displayPhone(selectedEmployee)}</strong></div>
              <div><Building2 size={19} /><span>Department</span><strong>{displayDepartment(selectedEmployee)}</strong></div>
              <div><Briefcase size={19} /><span>Designation</span><strong>{displayDesignation(selectedEmployee)}</strong></div>
              <div><Users size={19} /><span>Status</span><strong>{getEmployeeStatus(selectedEmployee)}</strong></div>
            </div>

            <div style={{ display: "flex", gap: 10 }}>
              {selectedEmployee.employeeId && (
                <Link
                  to={`/hr/employees/${encodeURIComponent(String(selectedEmployee.employeeId))}`}
                  className="employee-modal-done"
                  style={{ textAlign: "center", textDecoration: "none" }}
                >
                  Open Full Profile
                </Link>
              )}
              <button type="button" className="employee-modal-done secondary" onClick={closeDetails}>
                Close
              </button>
            </div>
          </section>
        </div>
      )}
    </main>
    </HRWorkspaceShell>
  );
}

export default EmployeeManagement;
