package eams.backend.employee.dto;

import eams.backend.employee.entity.Employee;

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
        Objects.requireNonNull(employee, "Employee must not be null.");
        return new EmployeeResponse(
                true,
                "Employee profile fetched successfully",
                new EmployeeProfile(
                        employee.getEmployeeId(),
                        employee.getEmployeeName(),
                        employee.getEmail(),
                        employee.getPhoneNumber(),
                        employee.getDepartment()
                )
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
     * Safe subset of employee profile fields exposed to the authenticated employee.
     */
    public record EmployeeProfile(
            String employeeId,
            String employeeName,
            String email,
            String phoneNumber,
            String department
    ) {

        @Override
        public String toString() {
            return "EmployeeProfile["
                    + "employeeId=[PROTECTED]"
                    + ", employeeName=[PROTECTED]"
                    + ", email=[PROTECTED]"
                    + ", phoneNumber=[PROTECTED]"
                    + ", department=[PROTECTED]"
                    + "]";
        }
    }
}
