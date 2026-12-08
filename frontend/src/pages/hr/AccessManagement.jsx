
import React, { useEffect, useMemo, useState } from "react";
import {
  Search,
  Users,
  ShieldCheck,
  ShieldAlert,
  RefreshCw,
  AlertCircle,
  LockKeyhole,
} from "lucide-react";

import api from "../../services/api";
import "./AccessManagement.css";

// Get employee list from the API response
function getUserList(data) {
  if (Array.isArray(data)) return data;
  if (Array.isArray(data?.users)) return data.users;
  if (Array.isArray(data?.employees)) return data.employees;
  if (Array.isArray(data?.data)) return data.data;
  if (Array.isArray(data?.data?.users)) return data.data.users;

  return [];
}

// Get employee name
function getUserName(user) {
  return (
    user.employeeName ||
    user.name ||
    user.fullName ||
    "Unknown User"
  );
}

// Get employee ID
function getUserId(user) {
  return user.employeeId || user.id || user.userId || "";
}

// Get employee role
function getUserRole(user) {
  return user.role || user.userRole || "Employee";
}

// Get account access status
function getAccessStatus(user) {
  if (typeof user.enabled === "boolean") {
    return user.enabled ? "Enabled" : "Disabled";
  }

  if (typeof user.active === "boolean") {
    return user.active ? "Enabled" : "Disabled";
  }

  if (typeof user.accountEnabled === "boolean") {
    return user.accountEnabled ? "Enabled" : "Disabled";
  }

  const status = String(user.status || "").toLowerCase();

  if (status === "active") return "Enabled";
  if (status === "inactive") return "Disabled";

  return "Unknown";
}

function AccessManagement() {
  const [users, setUsers] = useState([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [roleFilter, setRoleFilter] = useState("All");
  const [accessFilter, setAccessFilter] = useState("All");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // Fetch employees from backend
  const fetchUsers = async () => {
    try {
      setLoading(true);
      setError("");

      const response = await api.get("/api/hr/employees", {
        params: {
          page: 0,
          size: 100,
        },
      });

      setUsers(getUserList(response.data));
    } catch (err) {
      console.error("Access management loading error:", err);

      setError(
        err.response?.data?.message ||
          "Unable to load employee access details."
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchUsers();
  }, []);

  // Get available employee roles
  const roles = useMemo(() => {
    const values = users.map(getUserRole).filter(Boolean);

    return ["All", ...new Set(values)];
  }, [users]);

  // Filter employees
  const filteredUsers = useMemo(() => {
    return users.filter((user) => {
      const name = getUserName(user).toLowerCase();
      const id = String(getUserId(user)).toLowerCase();
      const email = String(user.email || "").toLowerCase();
      const role = getUserRole(user);
      const accessStatus = getAccessStatus(user);

      const search = searchTerm.trim().toLowerCase();

      const matchesSearch =
        name.includes(search) ||
        id.includes(search) ||
        email.includes(search);

      const matchesRole =
        roleFilter === "All" || role === roleFilter;

      const matchesAccess =
        accessFilter === "All" ||
        accessStatus === accessFilter;

      return (
        matchesSearch &&
        matchesRole &&
        matchesAccess
      );
    });
  }, [users, searchTerm, roleFilter, accessFilter]);

  // Account statistics
  const enabledCount = users.filter(
    (user) => getAccessStatus(user) === "Enabled"
  ).length;

  const disabledCount = users.filter(
    (user) => getAccessStatus(user) === "Disabled"
  ).length;

  const unknownCount = users.filter(
    (user) => getAccessStatus(user) === "Unknown"
  ).length;

  // Clear filters
  const clearFilters = () => {
    setSearchTerm("");
    setRoleFilter("All");
    setAccessFilter("All");
  };

  return (
    <main className="access-management-page">

      {/* Page Header */}
      <div className="access-management-header">
        <div>
          <h1>Access Management</h1>
          <p>
            Review employee accounts, roles, and access permissions
          </p>
        </div>

        <button
          type="button"
          className="access-refresh-button"
          onClick={fetchUsers}
          disabled={loading}
        >
          <RefreshCw size={17} />
          Refresh
        </button>
      </div>

      {/* Account Statistics */}
      <section className="access-stat-grid">

        <article className="access-stat-card">
          <div className="access-stat-icon total">
            <Users size={23} />
          </div>

          <div>
            <p>Total Accounts</p>
            <h2>{users.length}</h2>
          </div>
        </article>

        <article className="access-stat-card">
          <div className="access-stat-icon enabled">
            <ShieldCheck size={23} />
          </div>

          <div>
            <p>Enabled Accounts</p>
            <h2>{enabledCount}</h2>
          </div>
        </article>

        <article className="access-stat-card">
          <div className="access-stat-icon disabled">
            <ShieldAlert size={23} />
          </div>

          <div>
            <p>Disabled Accounts</p>
            <h2>{disabledCount}</h2>
          </div>
        </article>

      </section>

      {/* Employee Account List */}
      <section className="access-list-section">

        <div className="access-list-heading">
          <div>
            <h2>Employee Accounts</h2>
            <p>Review employee roles and account access</p>
          </div>

          <span className="access-result-count">
            {filteredUsers.length} accounts
          </span>
        </div>

        {/* Search and Filters */}
        <div className="access-filter-row">

          <div className="access-search-box">
            <Search size={19} />

            <input
              type="text"
              placeholder="Search name, ID, or email"
              value={searchTerm}
              onChange={(event) =>
                setSearchTerm(event.target.value)
              }
            />
          </div>

          <select
            value={roleFilter}
            onChange={(event) =>
              setRoleFilter(event.target.value)
            }
            aria-label="Filter by role"
          >
            {roles.map((role) => (
              <option key={role} value={role}>
                {role === "All" ? "All Roles" : role}
              </option>
            ))}
          </select>

          <select
            value={accessFilter}
            onChange={(event) =>
              setAccessFilter(event.target.value)
            }
            aria-label="Filter by account access"
          >
            <option value="All">All Access</option>
            <option value="Enabled">Enabled</option>
            <option value="Disabled">Disabled</option>
            <option value="Unknown">Unknown</option>
          </select>

          <button
            type="button"
            className="access-clear-button"
            onClick={clearFilters}
          >
            Clear
          </button>

        </div>

        {/* Error Message */}
        {error && (
          <div className="access-error-message" role="alert">
            <AlertCircle size={19} />

            <span>{error}</span>

            <button
              type="button"
              onClick={() => setError("")}
            >
              Dismiss
            </button>
          </div>
        )}

        {/* Loading */}
        {loading && (
          <div className="access-message">
            <RefreshCw
              size={23}
              className="access-loading-icon"
            />

            <p>Loading account information...</p>
          </div>
        )}

        {/* Empty State */}
        {!loading && !error && filteredUsers.length === 0 && (
          <div className="access-message">
            <Users size={27} />

            <p>
              {users.length === 0
                ? "No user accounts are available."
                : "No accounts match your selected filters."}
            </p>
          </div>
        )}

        {/* Employee Table */}
        {!loading && !error && filteredUsers.length > 0 && (
          <div className="access-table-wrapper">

            <table className="access-table">

              <thead>
                <tr>
                  <th>User</th>
                  <th>Employee ID</th>
                  <th>Email</th>
                  <th>Role</th>
                  <th>Account Access</th>
                </tr>
              </thead>

              <tbody>
                {filteredUsers.map((user, index) => {
                  const id = getUserId(user);
                  const role = getUserRole(user);
                  const accessStatus = getAccessStatus(user);

                  return (
                    <tr key={id || index}>

                      {/* Employee Name */}
                      <td>
                        <div className="access-user-cell">

                          <div className="access-user-avatar">
                            {getUserName(user)
                              .charAt(0)
                              .toUpperCase()}
                          </div>

                          <span>{getUserName(user)}</span>

                        </div>
                      </td>

                      {/* Employee ID */}
                      <td>
                        {id || "Not available"}
                      </td>

                      {/* Email */}
                      <td>
                        {user.email || "Not available"}
                      </td>

                      {/* Role */}
                      <td>
                        <span className="access-role-badge">
                          {role}
                        </span>
                      </td>

                      {/* Account Status */}
                      <td>
                        <span
                          className={`access-status ${
                            accessStatus === "Enabled"
                              ? "access-enabled"
                              : accessStatus === "Disabled"
                              ? "access-disabled"
                              : "access-unknown"
                          }`}
                        >
                          {accessStatus}
                        </span>
                      </td>

                    </tr>
                  );
                })}
              </tbody>

            </table>
          </div>
        )}

      </section>

      {/* Role-Based Access Information */}
      <section className="access-information-card">

        <div className="access-information-icon">
          <LockKeyhole size={22} />
        </div>

        <div>
          <h3>Role-Based Access Control</h3>

          <p>
            Employee accounts should only access employee features.
            HR accounts should have access to authorized HR features.
            The backend must enforce these permissions on every
            protected API request.
          </p>
        </div>

      </section>

    </main>
  );
}

export default AccessManagement;
