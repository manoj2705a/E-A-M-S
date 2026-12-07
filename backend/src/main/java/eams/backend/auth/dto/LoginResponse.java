package eams.backend.auth.dto;

import eams.backend.employee.entity.Role;

/**
 * Immutable response DTO returned after successful employee authentication.
 * Contains only safe employee profile summary fields and never exposes credentials.
 */
public record LoginResponse(
        boolean success,
        String message,
        String accessToken,
        String tokenType,
        long expiresIn,
        EmployeeSummary employee
) {

    public static final String BEARER_TOKEN_TYPE = "Bearer";

    public static LoginResponse success(String accessToken, long expiresInSeconds, EmployeeSummary employee) {
        return new LoginResponse(
                true,
                "Login successful",
                accessToken,
                BEARER_TOKEN_TYPE,
                expiresInSeconds,
                employee
        );
    }

    @Override
    public String toString() {
        return "LoginResponse["
                + "success=" + success
                + ", message=" + message
                + ", accessToken=[PROTECTED]"
                + ", tokenType=" + tokenType
                + ", expiresIn=" + expiresIn
                + ", employee=[PROTECTED]"
                + "]";
    }

    /**
     * Safe subset of employee details included in authentication responses.
     */
    public record EmployeeSummary(
            String employeeId,
            String employeeName,
            String email,
            String department,
            Role role
    ) {

        public EmployeeSummary(
                String employeeId,
                String employeeName,
                String email,
                String department) {
            this(employeeId, employeeName, email, department, Role.EMPLOYEE);
        }
    }
}
