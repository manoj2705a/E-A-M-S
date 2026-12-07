package eams.backend.employee.repository;

import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Employee} persistence and parameterized lookups.
 */
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    Optional<Employee> findByEmailIgnoreCase(String email);

    Optional<Employee> findByEmployeeId(String employeeId);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeId(String employeeId);

    /**
     * Fetches total, enabled, and disabled employee counts in a single aggregate query.
     */
    @Query("""
            SELECT new eams.backend.employee.repository.EmployeeAccountCounts(
                COUNT(e),
                COALESCE(SUM(CASE WHEN e.enabled = true THEN 1L ELSE 0L END), 0L),
                COALESCE(SUM(CASE WHEN e.enabled = false THEN 1L ELSE 0L END), 0L)
            )
            FROM Employee e
            """)
    EmployeeAccountCounts fetchAccountCounts();

    /**
     * Searches and filters employees with pagination using optional search text, department,
     * role, and enabled status.
     */
    @Query("""
            SELECT e
            FROM Employee e
            WHERE (:searchLower IS NULL
                   OR LOCATE(:searchLower, LOWER(e.employeeId)) > 0
                   OR LOCATE(:searchLower, LOWER(e.employeeName)) > 0
                   OR LOCATE(:searchLower, LOWER(e.email)) > 0
                   OR LOCATE(:searchLower, LOWER(e.department)) > 0)
              AND (:departmentLower IS NULL OR LOWER(e.department) = :departmentLower)
              AND (:role IS NULL OR e.role = :role)
              AND (:enabled IS NULL OR e.enabled = :enabled)
            """)
    Page<Employee> searchEmployees(
            @Param("searchLower") String searchLower,
            @Param("departmentLower") String departmentLower,
            @Param("role") Role role,
            @Param("enabled") Boolean enabled,
            Pageable pageable
    );
}
