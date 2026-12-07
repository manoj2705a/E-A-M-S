
package eams.backend.employee.service;

import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.dto.CreateEmployeeRequest;
import eams.backend.employee.dto.EmployeeListResponse;
import eams.backend.employee.dto.UpdateEmployeeRequest;
import eams.backend.employee.dto.UpdateEmployeeStatusRequest;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.exception.ResourceNotFoundException;
import eams.backend.exception.DuplicateResourceException;
import eams.backend.hr.dto.HrEmployeeListResponse;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Service providing employee profile access and HR employee management.
 */
@Service
public class EmployeeService {

    private static final int MAX_PAGE_SIZE = 100;

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    public EmployeeService(
            EmployeeRepository employeeRepository,
            PasswordEncoder passwordEncoder) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getProfile(String employeeId) {
        Employee employee = findByEmployeeIdOrThrow(
                employeeId,
                "Employee profile not found"
        );

        return EmployeeResponse.fromEmployee(employee);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeDetailsForHr(String employeeId) {
        Employee employee = findByEmployeeIdOrThrow(
                employeeId,
                "Employee not found"
        );

        return EmployeeResponse.fromEmployee(
                employee,
                "Employee details fetched successfully"
        );
    }

    @Transactional(readOnly = true)
    public HrEmployeeListResponse getEmployeesForHr(
            String search,
            String department,
            Role role,
            Boolean enabled,
            int page,
            int size) {

        if (page < 0) {
            throw new IllegalArgumentException(
                    "Page index must be zero or positive."
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }

        String searchLower = normalizeFilter(search);
        String departmentLower = normalizeFilter(department);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.ASC, "employeeId")
        );

        Page<EmployeeResponse.EmployeeProfile> employeePage =
                employeeRepository.searchEmployees(
                        searchLower,
                        departmentLower,
                        role,
                        enabled,
                        pageable
                ).map(EmployeeResponse.EmployeeProfile::fromEmployee);

        return HrEmployeeListResponse.fromPage(employeePage);
    }

    @Transactional(readOnly = true)
    public List<EmployeeListResponse> getAllEmployees() {
        return employeeRepository.findAll()
                .stream()
                .map(EmployeeListResponse::fromEmployee)
                .toList();
    }

    @Transactional
    public EmployeeListResponse createEmployee(CreateEmployeeRequest request) {

        String employeeId = request.employeeId().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (employeeRepository.existsByEmployeeId(employeeId)) {
            throw new DuplicateResourceException(
                    "Employee ID is already registered"
            );
        }

        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException(
                    "Email is already registered"
            );
        }

        Employee employee = Employee.builder()
                .employeeId(employeeId)
                .employeeName(request.employeeName().trim())
                .email(email)
                .phoneNumber(request.phoneNumber().trim())
                .department(request.department().trim())
                .role(request.role())
                .password(passwordEncoder.encode(request.password()))
                .build();

        Employee savedEmployee = employeeRepository.save(employee);

        return EmployeeListResponse.fromEmployee(savedEmployee);
    }

    @Transactional
    public EmployeeListResponse updateEmployee(
            String employeeId,
            UpdateEmployeeRequest request) {

        String normalizedEmployeeId = employeeId.trim();

        Employee employee = employeeRepository
                .findByEmployeeId(normalizedEmployeeId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Employee not found")
                );

        String email = request.email()
                .trim()
                .toLowerCase(Locale.ROOT);

        employeeRepository.findByEmailIgnoreCase(email)
                .filter(existingEmployee ->
                        !existingEmployee.getEmployeeId()
                                .equals(normalizedEmployeeId))
                .ifPresent(existingEmployee -> {
                    throw new DuplicateResourceException(
                            "Email is already registered"
                    );
                });

        employee.setEmployeeName(request.employeeName().trim());
        employee.setEmail(email);
        employee.setPhoneNumber(request.phoneNumber().trim());
        employee.setDepartment(request.department().trim());

        Employee updatedEmployee = employeeRepository.save(employee);

        return EmployeeListResponse.fromEmployee(updatedEmployee);
    }

    @Transactional
    public EmployeeListResponse updateEmployeeStatus(
            String employeeId,
            UpdateEmployeeStatusRequest request) {

        Employee employee = employeeRepository
                .findByEmployeeId(employeeId.trim())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Employee not found")
                );

        employee.setEnabled(request.active());

        Employee updatedEmployee = employeeRepository.save(employee);

        return EmployeeListResponse.fromEmployee(updatedEmployee);
    }

    private Employee findByEmployeeIdOrThrow(
            String employeeId,
            String notFoundMessage) {

        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException(
                    "Employee ID must not be blank."
            );
        }

        return employeeRepository
                .findByEmployeeId(employeeId.trim())
                .orElseThrow(() ->
                        new ResourceNotFoundException(notFoundMessage)
                );
    }

    private static String normalizeFilter(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();

        return trimmed.isEmpty()
                ? null
                : trimmed.toLowerCase(Locale.ROOT);
    }
}
