
import React, { useEffect, useMemo, useState } from "react";
import {
  Search,
  Users,
  ShieldCheck,
  ShieldAlert,
  RefreshCw,
  AlertCircle,
  User,
  Mail,
  LockKeyhole,
} from "lucide-react";
import api from "../../services/api";
import "./AccessManagement.css";

function getUserList(data) {
  if (Array.isArray(data)) return data;
  if (Array.isArray(data?.users)) return data.users;
  if (Array.isArray(data?.employees)) return data.employees;
  if (Array.isArray(data?.data)) return data.data;
  if (Array.isArray(data?.data?.users)) return data.data.users;
  return [];
}

function getUserName(user) {
  return user.employeeName || user.name || user.fullName || "Unknown User";
}

function getUserId(user) {
  return user.employeeId || user.id || user.userId || "";
}

function getUserRole(user) {
  return user.role || user.userRole || "Employee";
}

function hasAccess(user) {
  if (typeof user.enabled === "boolean") return user.enabled;
  if (typeof user.active === "boolean") return user.active;
  if (typeof user.accountEnabled === "boolean") {
    return user.accountEnabled;
  }

  return String(user.status || "").toLowerCase() === "active";
}

function AccessManagement() {
  const [users, setUsers] = useState([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [roleFilter, setRoleFilter] = useState("All");
  const [accessFilter, setAccessFilter] = useState("All");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [updatingId, setUpdatingId] = useState(null);
  const [actionMessage, setActionMessage] = useState("");

  const fetchUsers = async () => {
    try {
      setLoading(true);
      setError("");
      setActionMessage("");

      const response = await api.get("/api/hr/access");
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

  const roles = useMemo(() => {
    const values = users.map(getUserRole).filter(Boolean);
    return ["All", ...new Set(values)];
  }, [users]);

  const filteredUsers = useMemo(() => {
    return users.filter((user) => {
      const name = getUserName(user).toLowerCase();
      const id = String(getUserId(user)).toLowerCase();
      const email = String(user.email || "").toLowerCase();
      const role = getUserRole(user);
      const enabled = hasAccess(user);
      const search = searchTerm.trim().toLowerCase();

      const matchesSearch =
        name.includes(search) ||
        id.includes(search) ||
        email.includes(search);

      const matchesRole =
        roleFilter === "All" || role === roleFilter;

      const matchesAccess =
        accessFilter === "All" ||
        (accessFilter === "Enabled" && enabled) ||
        (accessFilter === "Disabled" && !enabled);

      return matchesSearch && matchesRole && matchesAccess;
    });
  }, [users, searchTerm, roleFilter, accessFilter]);

  const enabledCount = users.filter(hasAccess).length;
  const disabledCount = users.length - enabledCount;

  const updateAccess = async (user, enabled) => {
    const id = getUserId(user);

    if (!id) {
      setError("This user does not have an ID that can be updated.");
      return;
    }

    try {
      setUpdatingId(id);
      setError("");
      setActionMessage("");

      await api.patch(
        `/api/hr/access/${encodeURIComponent(id)}`,
        { enabled }
      );

      setUsers((previousUsers) =>
        previousUsers.map((item) =>
          getUserId(item) === id
            ? {
                ...item,
                enabled,
                active: enabled,
                status: enabled ? "Active" : "Inactive",
              }
            : item
        )
      );

      setActionMessage(
        `${getUserName(user)}'s access has been ${
          enabled ? "enabled" : "disabled"
        }.`
      );
    } catch (err) {
      console.error("Access update error:", err);

      setError(
        err.response?.data?.message ||
          "Unable to update access. Please try again."
      );
    } finally {
      setUpdatingId(null);
    }
  };

  const updateRole = async (user, role) => {
    const id = getUserId(user);

    if (!id) {
      setError("This user does not have an ID that can be updated.");
      return;
    }

    try {
      setUpdatingId(id);
      setError("");
      setActionMessage("");

      await api.patch(
        `/api/hr/access/${encodeURIComponent(id)}/role`,
        { role }
      );

      setUsers((previousUsers) =>
        previousUsers.map((item) =>
          getUserId(item) === id
            ? { ...item, role }
            : item
        )
      );

      setActionMessage(
        `${getUserName(user)}'s role has been updated to ${role}.`
      );
    } catch (err) {
      console.error("Role update error:", err);

      setError(
        err.response?.data?.message ||
          "Unable to update the user's role."
      );
    } finally {
      setUpdatingId(null);
    }
  };

  const clearFilters = () => {
    setSearchTerm("");
    setRoleFilter("All");
    setAccessFilter("All");
  };

  return (
    <main className="access-management-page">
      <div className="access-management-header">
        <div>
          <h1>Access Management</h1>
          <p>Manage employee accounts, roles, and access permissions</p>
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

      <section className="access-list-section">
        <div className="access-list-heading">
          <div>
            <h2>Employee Accounts</h2>
            <p>Review user roles and account access</p>
          </div>

          <span className="access-result-count">
            {filteredUsers.length} accounts
          </span>
        </div>

        <div className="access-filter-row">
          <div className="access-search-box">
            <Search size={19} />
            <input
              type="text"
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
            {roles.map((role) => (
              <option key={role} value={role}>
                {role === "All" ? "All Roles" : role}
              </option>
            ))}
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

        {actionMessage && (
          <div className="access-success-message" role="status">
            <ShieldCheck size={18} />
            <span>{actionMessage}</span>
          </div>
        )}

        {error && (
          <div className="access-error-message" role="alert">
            <AlertCircle size={19} />
            <span>{error}</span>
            <button type="button" onClick={() => setError("")}>
              Dismiss
            </button>
          </div>
        )}

        {loading && (
          <div className="access-message">
            <RefreshCw
              size={23}
              className="access-loading-icon"
            />
            <p>Loading account information...</p>
          </div>
        )}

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

        {!loading && filteredUsers.length > 0 && (
          <div className="access-table-wrapper">
            <table className="access-table">
              <thead>
                <tr>
                  <th>User</th>
                  <th>Employee ID</th>
                  <th>Email</th>
                  <th>Role</th>
                  <th>Account Access</th>
                  <th>Change Role</th>
                  <th>Manage Access</th>
                </tr>
              </thead>

              <tbody>
                {filteredUsers.map((user, index) => {
                  const id = getUserId(user);
                  const enabled = hasAccess(user);
                  const role = getUserRole(user);
                  const isUpdating = updatingId === id;

                  return (
                    <tr key={id || index}>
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

                      <td>{id || "Not available"}</td>
                      <td>{user.email || "Not available"}</td>

                      <td>
                        <span className="access-role-badge">
                          {role}
                        </span>
                      </td>

                      <td>
                        <span
                          className={`access-status ${
                            enabled ? "access-enabled" : "access-disabled"
                          }`}
                        >
                          {enabled ? "Enabled" : "Disabled"}
                        </span>
                      </td>

                      <td>
                        <select
                          className="access-role-select"
                          value={role}
                          disabled={isUpdating}
                          onChange={(event) =>
                            updateRole(user, event.target.value)
                          }
                          aria-label={`Change role for ${getUserName(user)}`}
                        >
                          <option value="Employee">Employee</option>
                          <option value="HR">HR</option>
                        </select>
                      </td>

                      <td>
                        <button
                          type="button"
                          className={`access-toggle-button ${
                            enabled ? "disable-account" : "enable-account"
                          }`}
                          disabled={isUpdating}
                          onClick={() => updateAccess(user, !enabled)}
                        >
                          {isUpdating ? (
                            "Updating..."
                          ) : enabled ? (
                            "Disable"
                          ) : (
                            "Enable"
                          )}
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
