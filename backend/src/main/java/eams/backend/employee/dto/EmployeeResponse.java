package eams.backend.employee.dto;

import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;

import java.util.Objects;

/**
 * Immutable response DTO returned for the authenticated employee's profile.
 * Excludes credentials, database identifiers, and audit timestamps.
 */
public record EmployeeResponse(
        boolean success,
        String message,
        EmployeeProfile employee
) {

    public static EmployeeResponse fromEmployee(Employee employee) {
        return fromEmployee(employee, "Employee profile fetched successfully");
    }

    public static EmployeeResponse fromEmployee(Employee employee, String message) {
        Objects.requireNonNull(employee, "Employee must not be null.");
        String safeMessage = (message == null || message.isBlank())
                ? "Employee profile fetched successfully"
                : message;
        return new EmployeeResponse(
                true,
                safeMessage,
                EmployeeProfile.fromEmployee(employee)
        );
    }

    @Override
    public String toString() {
        return "EmployeeResponse["
                + "success=" + success
                + ", message=" + message
                + ", employee=[PROTECTED]"
                + "]";
    }

    /**
     * Safe subset of employee profile fields exposed to authorized callers.
     */
    public record EmployeeProfile(
            String employeeId,
            String employeeName,
            String email,
            String phoneNumber,
            String department,
            Role role,
            boolean enabled
    ) {

        public EmployeeProfile(
                String employeeId,
                String employeeName,
                String email,
                String phoneNumber,
                String department) {
            this(employeeId, employeeName, email, phoneNumber, department, Role.EMPLOYEE, true);
        }

        public EmployeeProfile(
                String employeeId,
                String employeeName,
                String email,
                String phoneNumber,
                String department,
                Role role) {
            this(employeeId, employeeName, email, phoneNumber, department, role, true);
        }

        public static EmployeeProfile fromEmployee(Employee employee) {
            Objects.requireNonNull(employee, "Employee must not be null.");
            return new EmployeeProfile(
                    employee.getEmployeeId(),
                    employee.getEmployeeName(),
                    employee.getEmail(),
                    employee.getPhoneNumber(),
                    employee.getDepartment(),
                    employee.getRole() != null ? employee.getRole() : Role.EMPLOYEE,
                    employee.isEnabled()
            );
        }

        @Override
        public String toString() {
            return "EmployeeProfile["
                    + "employeeId=[PROTECTED]"
                    + ", employeeName=[PROTECTED]"
                    + ", email=[PROTECTED]"
                    + ", phoneNumber=[PROTECTED]"
                    + ", department=[PROTECTED]"
                    + ", role=" + role
                    + ", enabled=" + enabled
                    + "]";
        }
    }
}
