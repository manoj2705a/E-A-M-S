package eams.backend.auth.security;

import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Spring Security {@link UserDetails} implementation backed by safe {@link Employee} authentication attributes.
 * Loads role authorities and account status dynamically from the persisted employee record and never exposes
 * password hashes or personal email addresses in {@link #toString()}.
 */
public class EmployeeUserDetails implements UserDetails, CredentialsContainer {

    private final String employeeId;
    private final String username;
    private String password;
    private final Role role;
    private final boolean enabled;
    private final Collection<? extends GrantedAuthority> authorities;

    public EmployeeUserDetails(String employeeId, String username, String password) {
        this(employeeId, username, password, Role.EMPLOYEE, true);
    }

    public EmployeeUserDetails(
            String employeeId,
            String username,
            String password,
            Role role,
            boolean enabled) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Employee ID must not be blank.");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username must not be blank.");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Password must not be blank.");
        }
        this.employeeId = employeeId;
        this.username = username;
        this.password = password;
        this.role = Objects.requireNonNull(role, "Role must not be null.");
        this.enabled = enabled;
        this.authorities = List.of(new SimpleGrantedAuthority(this.role.asAuthority()));
    }

    public static EmployeeUserDetails fromEmployee(Employee employee) {
        Objects.requireNonNull(employee, "Employee must not be null.");
        return new EmployeeUserDetails(
                employee.getEmployeeId(),
                employee.getEmail(),
                employee.getPassword(),
                employee.getRole(),
                employee.isEnabled()
        );
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public Role getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void eraseCredentials() {
        this.password = null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EmployeeUserDetails other)) {
            return false;
        }
        return Objects.equals(employeeId, other.employeeId) && Objects.equals(username, other.username);
    }

    @Override
    public int hashCode() {
        return Objects.hash(employeeId, username);
    }

    @Override
    public String toString() {
        return "EmployeeUserDetails["
                + "employeeId=" + employeeId
                + ", username=[PROTECTED]"
                + ", password=[PROTECTED]"
                + ", authorities=" + authorities
                + "]";
    }
}
