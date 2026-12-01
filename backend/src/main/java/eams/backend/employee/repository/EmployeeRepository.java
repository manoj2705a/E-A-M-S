package eams.backend.employee.repository;

import eams.backend.employee.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Employee} persistence and parameterized lookups.
 */
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    Optional<Employee> findByEmailIgnoreCase(String email);

    Optional<Employee> findByEmployeeId(String employeeId);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeId(String employeeId);
}
