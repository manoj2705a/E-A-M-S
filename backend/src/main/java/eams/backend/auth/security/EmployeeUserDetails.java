package eams.backend.auth.security;

import eams.backend.employee.entity.Employee;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Spring Security {@link UserDetails} implementation backed by safe {@link Employee} authentication attributes.
 * Never exposes password hashes or personal email addresses in {@link #toString()}.
 */
public class EmployeeUserDetails implements UserDetails, CredentialsContainer {

    private static final List<GrantedAuthority> DEFAULT_AUTHORITIES =
            List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"));

    private final String employeeId;
    private final String username;
    private String password;
    private final Collection<? extends GrantedAuthority> authorities;

    public EmployeeUserDetails(String employeeId, String username, String password) {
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
        this.authorities = DEFAULT_AUTHORITIES;
    }

    public static EmployeeUserDetails fromEmployee(Employee employee) {
        Objects.requireNonNull(employee, "Employee must not be null.");
        return new EmployeeUserDetails(
                employee.getEmployeeId(),
                employee.getEmail(),
                employee.getPassword()
        );
    }

    public String getEmployeeId() {
        return employeeId;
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
        return true;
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
