package eams.backend.employee.service;

import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.exception.ResourceNotFoundException;
import eams.backend.hr.dto.HrEmployeeListResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Service providing read-only access to employee profiles and HR directory views.
 */
@Service
public class EmployeeService {

    private static final int MAX_PAGE_SIZE = 100;

    private final EmployeeRepository employeeRepository;

    public EmployeeService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    /**
     * Retrieves the profile of the authenticated employee identified by {@code employeeId}.
     */
    @Transactional(readOnly = true)
    public EmployeeResponse getProfile(String employeeId) {
        Employee employee = findByEmployeeIdOrThrow(employeeId, "Employee profile not found");
        return EmployeeResponse.fromEmployee(employee);
    }

    /**
     * Retrieves safe employee details for HR inspection using business {@code employeeId}.
     */
    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeDetailsForHr(String employeeId) {
        Employee employee = findByEmployeeIdOrThrow(employeeId, "Employee not found");
        return EmployeeResponse.fromEmployee(employee, "Employee details fetched successfully");
    }

    /**
     * Retrieves a paginated, optionally filtered and searched list of employees for HR views.
     */
    @Transactional(readOnly = true)
    public HrEmployeeListResponse getEmployeesForHr(
            String search,
            String department,
            Role role,
            Boolean enabled,
            int page,
            int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be zero or positive.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }

        String searchLower = normalizeFilter(search);
        String departmentLower = normalizeFilter(department);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "employeeId"));

        Page<EmployeeResponse.EmployeeProfile> employeePage = employeeRepository
                .searchEmployees(searchLower, departmentLower, role, enabled, pageable)
                .map(EmployeeResponse.EmployeeProfile::fromEmployee);

        return HrEmployeeListResponse.fromPage(employeePage);
    }

    private Employee findByEmployeeIdOrThrow(String employeeId, String notFoundMessage) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Employee ID must not be blank.");
        }
        return employeeRepository.findByEmployeeId(employeeId.trim())
                .orElseThrow(() -> new ResourceNotFoundException(notFoundMessage));
    }

    private static String normalizeFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
