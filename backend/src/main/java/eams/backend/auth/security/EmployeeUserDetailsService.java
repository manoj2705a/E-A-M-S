package eams.backend.auth.security;

import eams.backend.employee.entity.Employee;
import eams.backend.employee.repository.EmployeeRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads {@link Employee} authentication details by email for Spring Security authentication.
 */
@Service
public class EmployeeUserDetailsService implements UserDetailsService {

    private static final String GENERIC_AUTH_FAILURE_MESSAGE = "Invalid credentials";

    private final EmployeeRepository employeeRepository;

    public EmployeeUserDetailsService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        if (username == null || username.isBlank()) {
            throw new UsernameNotFoundException(GENERIC_AUTH_FAILURE_MESSAGE);
        }

        String normalizedEmail = username.trim();
        Employee employee = employeeRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UsernameNotFoundException(GENERIC_AUTH_FAILURE_MESSAGE));

        return EmployeeUserDetails.fromEmployee(employee);
    }

    @Transactional(readOnly = true)
    public EmployeeUserDetails loadUserByEmployeeId(String employeeId) throws UsernameNotFoundException {
        if (employeeId == null || employeeId.isBlank()) {
            throw new UsernameNotFoundException(GENERIC_AUTH_FAILURE_MESSAGE);
        }

        String normalizedEmployeeId = employeeId.trim();
        Employee employee = employeeRepository.findByEmployeeId(normalizedEmployeeId)
                .orElseThrow(() -> new UsernameNotFoundException(GENERIC_AUTH_FAILURE_MESSAGE));

        if (!employee.isEnabled()) {
            throw new UsernameNotFoundException(GENERIC_AUTH_FAILURE_MESSAGE);
        }

        return EmployeeUserDetails.fromEmployee(employee);
    }
}
