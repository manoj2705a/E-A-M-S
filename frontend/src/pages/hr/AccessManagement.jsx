import HRWorkspaceShell from "./HRWorkspaceShell";
import { useCallback, useEffect, useState } from "react";
import {
  Search,
  Users,
  ShieldCheck,
  ShieldAlert,
  RefreshCw,
  AlertCircle,
  LockKeyhole,
  ChevronLeft,
  ChevronRight,
} from "lucide-react";
import api from "../../services/api";
import "./AccessManagement.css";

const PAGE_SIZE = 10;

function getUserName(user) {
  return user.employeeName || user.name || "Unknown User";
}

function getUserId(user) {
  return user.employeeId || user.id || "";
}

function getUserRole(user) {
  return String(user.role || user.userRole || "EMPLOYEE").replace(/^ROLE_/, "");
}

function getAccessStatus(user) {
  if (typeof user.enabled === "boolean") {
    return user.enabled ? "Enabled" : "Disabled";
  }
  if (typeof user.active === "boolean") {
    return user.active ? "Enabled" : "Disabled";
  }
  return "Unknown";
}

function getErrorMessage(error) {
  return (
    error.response?.data?.message ||
    error.message ||
    "Unable to complete the account request."
  );
}

function AccessManagement() {
  const [users, setUsers] = useState([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [roleFilter, setRoleFilter] = useState("All");
  const [accessFilter, setAccessFilter] = useState("All");

  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);

  const [loading, setLoading] = useState(true);
  const [updatingId, setUpdatingId] = useState("");
  const [error, setError] = useState("");
  const [actionError, setActionError] = useState("");

  const fetchUsers = useCallback(
    async (requestedPage = page) => {
      try {
        setLoading(true);
        setError("");

        const params = {
          page: requestedPage,
          size: PAGE_SIZE,
        };

        if (searchTerm.trim()) params.search = searchTerm.trim();
        if (roleFilter !== "All") params.role = roleFilter;
        if (accessFilter !== "All") {
          params.enabled = accessFilter === "Enabled";
        }

        const response = await api.get("/api/hr/employees", { params });
        const data = response.data;

        if (data?.success === false) {
          throw new Error(data.message || "Unable to load account information.");
        }

        setUsers(Array.isArray(data?.employees) ? data.employees : []);
        setPage(Number(data?.page ?? requestedPage));
        setTotalPages(Number(data?.totalPages ?? 0));
        setTotalElements(Number(data?.totalElements ?? 0));
      } catch (requestError) {
        setUsers([]);
        setTotalPages(0);
        setTotalElements(0);
        setError(getErrorMessage(requestError));
      } finally {
        setLoading(false);
      }
    },
    [page, searchTerm, roleFilter, accessFilter]
  );

  useEffect(() => {
    setPage(0);
  }, [searchTerm, roleFilter, accessFilter]);

  useEffect(() => {
    fetchUsers(page);
  }, [fetchUsers, page]);

  const enabledCount = users.filter(
    (user) => getAccessStatus(user) === "Enabled"
  ).length;
  const disabledCount = users.filter(
    (user) => getAccessStatus(user) === "Disabled"
  ).length;

  const updateAccess = async (user) => {
    const employeeId = user.employeeId;
    if (!employeeId) {
      setActionError("This account does not contain an employee ID.");
      return;
    }

    const currentlyEnabled = user.enabled === true;
    const nextEnabled = !currentlyEnabled;
    const actionLabel = nextEnabled ? "enable" : "disable";

    if (
      !window.confirm(
        `Are you sure you want to ${actionLabel} ${getUserName(user)}'s account?`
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

      await fetchUsers(page);
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setUpdatingId("");
    }
  };

  const clearFilters = () => {
    setSearchTerm("");
    setRoleFilter("All");
    setAccessFilter("All");
    setPage(0);
  };

  return (
    <HRWorkspaceShell role="HR">
      <main className="access-management-page">
        <style>{`
        .access-pagination {
          display: flex;
          justify-content: space-between;
          align-items: center;
          gap: 12px;
          padding: 14px 0 2px;
          color: #71847b;
          font-size: 13px;
        }
        .access-pagination-actions,
        .access-row-actions {
          display: flex;
          flex-wrap: wrap;
          gap: 8px;
        }
        .access-pagination button,
        .access-toggle-button {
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
        .access-pagination button:disabled,
        .access-toggle-button:disabled {
          opacity: .5;
          cursor: not-allowed;
        }
        .access-toggle-button.disable {
          color: #b42318;
          border-color: #f1c6c2;
        }
        .access-toggle-button.enable {
          color: #167044;
          border-color: #b9dfc9;
        }
        .access-action-error {
          margin: 12px 0;
          padding: 10px 12px;
          border-radius: 8px;
          color: #9f1239;
          background: #fff1f2;
        }
        @media (max-width: 600px) {
          .access-pagination { align-items: flex-start; flex-direction: column; }
        }
      `}</style>

        <div className="access-management-header">
          <div>
            <h1>Access Management</h1>
            <p>Review employee roles and manage account access.</p>
          </div>
          <button
            type="button"
            className="access-refresh-button"
            onClick={() => fetchUsers(page)}
            disabled={loading}
          >
            <RefreshCw size={17} />
            Refresh
          </button>
        </div>

        <section className="access-stat-grid">
          <article className="access-stat-card">
            <div className="access-stat-icon total"><Users size={23} /></div>
            <div><p>Total Accounts on this page</p><h2>{users.length}</h2></div>
          </article>
          <article className="access-stat-card">
            <div className="access-stat-icon enabled"><ShieldCheck size={23} /></div>
            <div><p>Enabled on this page</p><h2>{enabledCount}</h2></div>
          </article>
          <article className="access-stat-card">
            <div className="access-stat-icon disabled"><ShieldAlert size={23} /></div>
            <div><p>Disabled on this page</p><h2>{disabledCount}</h2></div>
          </article>
        </section>

        <section className="access-list-section">
          <div className="access-list-heading">
            <div>
              <h2>Employee Accounts</h2>
              <p>Search accounts, review roles, and enable or disable access.</p>
            </div>
            <span className="access-result-count">{totalElements} accounts</span>
          </div>

          <div className="access-filter-row">
            <div className="access-search-box">
              <Search size={19} />
              <input
                type="search"
                placeholder="Search name, ID, or email"
                value={searchTerm}
                onChange={(event) => setSearchTerm(event.target.value)}
              />
            </div>

            <select
              value={roleFilter}
              onChange={(event) => setRoleFilter(event.target.value)}
              aria-label="Filter by role"
            >
              <option value="All">All Roles</option>
              <option value="EMPLOYEE">Employee</option>
              <option value="HR">HR</option>
            </select>

            <select
              value={accessFilter}
              onChange={(event) => setAccessFilter(event.target.value)}
              aria-label="Filter by account access"
            >
              <option value="All">All Access</option>
              <option value="Enabled">Enabled</option>
              <option value="Disabled">Disabled</option>
            </select>

            <button
              type="button"
              className="access-clear-button"
              onClick={clearFilters}
            >
              Clear
            </button>
          </div>

          {actionError && (
            <div className="access-action-error" role="alert">
              {actionError}
              <button type="button" onClick={() => setActionError("")}>Dismiss</button>
            </div>
          )}

          {error && (
            <div className="access-error-message" role="alert">
              <AlertCircle size={19} />
              <span>{error}</span>
              <button type="button" onClick={() => fetchUsers(page)}>Try again</button>
            </div>
          )}

          {loading && (
            <div className="access-message">
              <RefreshCw size={23} className="access-loading-icon" />
              <p>Loading account information...</p>
            </div>
          )}

          {!loading && !error && users.length === 0 && (
            <div className="access-message">
              <Users size={27} />
              <p>No accounts match your search or filters.</p>
            </div>
          )}

          {!loading && !error && users.length > 0 && (
            <div className="access-table-wrapper">
              <table className="access-table">
                <thead>
                  <tr>
                    <th>User</th>
                    <th>Employee ID</th>
                    <th>Email</th>
                    <th>Role</th>
                    <th>Account Access</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((user, index) => {
                    const id = getUserId(user);
                    const status = getAccessStatus(user);
                    const isUpdating = updatingId === id;

                    return (
                      <tr key={id || index}>
                        <td>
                          <div className="access-user-cell">
                            <div className="access-user-avatar">
                              {getUserName(user).charAt(0).toUpperCase()}
                            </div>
                            <span>{getUserName(user)}</span>
                          </div>
                        </td>
                        <td>{id || "Not available"}</td>
                        <td>{user.email || "Not available"}</td>
                        <td><span className="access-role-badge">{getUserRole(user)}</span></td>
                        <td>
                          <span
                            className={`access-status ${status === "Enabled"
                              ? "access-enabled"
                              : status === "Disabled"
                                ? "access-disabled"
                                : "access-unknown"
                              }`}
                          >
                            {status}
                          </span>
                        </td>
                        <td>
                          <div className="access-row-actions">
                            <button
                              type="button"
                              className={`access-toggle-button ${status === "Enabled" ? "disable" : "enable"
                                }`}
                              disabled={isUpdating || status === "Unknown"}
                              onClick={() => updateAccess(user)}
                            >
                              {isUpdating
                                ? "Updating..."
                                : status === "Enabled"
                                  ? "Disable"
                                  : "Enable"}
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

          <div className="access-pagination">
            <span>
              Showing {users.length} of {totalElements} accounts · Page{" "}
              {totalPages === 0 ? 0 : page + 1} of {totalPages}
            </span>
            <div className="access-pagination-actions">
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

        <section className="access-information-card">
          <div className="access-information-icon"><LockKeyhole size={22} /></div>
          <div>
            <h3>Role-Based Access Control</h3>
            <p>
              Employee accounts should only access employee features. HR accounts
              should have access to authorized HR features. The backend must enforce
              these permissions on every protected API request.
            </p>
          </div>
        </section>
      </main>
    </HRWorkspaceShell>
  );
}
export default AccessManagement;
