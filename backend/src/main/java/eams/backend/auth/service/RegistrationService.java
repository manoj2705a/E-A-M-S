
package eams.backend.auth.service;

import eams.backend.auth.dto.RegisterRequest;
import eams.backend.auth.dto.RegisterResponse;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.exception.DuplicateResourceException;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Service handling new employee account registration with field normalization,
 * duplicate prevention, and BCrypt password hashing.
 */
@Service
public class RegistrationService {

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(
            EmployeeRepository employeeRepository,
            PasswordEncoder passwordEncoder) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Registers a new employee account after normalizing profile attributes,
     * checking duplicates, and hashing the raw password with BCrypt.
     */
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "Registration request must not be null."
            );
        }

        String normalizedEmployeeId = request.employeeId().trim();
        String normalizedEmployeeName = request.employeeName().trim();
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        String normalizedPhoneNumber = request.phoneNumber().trim();
        String normalizedDepartment = request.department().trim();

        if (employeeRepository.existsByEmployeeId(normalizedEmployeeId)) {
            throw new DuplicateResourceException(
                    "Employee ID is already registered"
            );
        }

        if (employeeRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException(
                    "Email is already registered"
            );
        }

        String encodedPassword = passwordEncoder.encode(request.password());

        Employee employee = Employee.builder()
                .employeeId(normalizedEmployeeId)
                .employeeName(normalizedEmployeeName)
                .email(normalizedEmail)
                .phoneNumber(normalizedPhoneNumber)
                .department(normalizedDepartment)
                .role(Role.EMPLOYEE)
                .password(encodedPassword)
                .enabled(true)
                .build();

        employeeRepository.save(employee);

        return RegisterResponse.registeredSuccessfully();
    }
}
