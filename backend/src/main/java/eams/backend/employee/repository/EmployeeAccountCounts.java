package eams.backend.employee.repository;

/**
 * Projection record holding aggregate employee account counts.
 */
public record EmployeeAccountCounts(
        long totalEmployees,
        long enabledEmployees,
        long disabledEmployees
) {
}
