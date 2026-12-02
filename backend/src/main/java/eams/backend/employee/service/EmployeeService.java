package eams.backend.employee.service;

import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service providing read-only access to the authenticated employee's own profile.
 */
@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    public EmployeeService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    /**
     * Retrieves the profile of the employee identified by {@code employeeId}.
     */
    @Transactional(readOnly = true)
    public EmployeeResponse getProfile(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Employee ID must not be blank.");
        }

        Employee employee = employeeRepository.findByEmployeeId(employeeId.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found"));

        return EmployeeResponse.fromEmployee(employee);
    }
}
