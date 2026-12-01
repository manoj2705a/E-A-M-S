package eams.backend.employee.repository;

import eams.backend.employee.entity.Employee;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class EmployeeRepositoryTest {

    @Autowired
    private EmployeeRepository employeeRepository;

    private Employee createSampleEmployee(String employeeId, String email) {
        return Employee.builder()
                .employeeId(employeeId)
                .employeeName("Test Sample User")
                .email(email)
                .phoneNumber("+15550100001")
                .department("Engineering")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .build();
    }

    @Test
    void shouldSaveAndFindEmployeeByEmailAndEmployeeId() {
        Employee saved = employeeRepository.saveAndFlush(
                createSampleEmployee("EMP-TEST-001", "sample.user1@example.test")
        );

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.toString()).doesNotContain("dummybcryptpasswordhashvaluefortestonly");

        Optional<Employee> byEmail = employeeRepository.findByEmailIgnoreCase("SAMPLE.USER1@EXAMPLE.TEST");
        assertThat(byEmail).isPresent();
        assertThat(byEmail.get().getEmployeeId()).isEqualTo("EMP-TEST-001");

        Optional<Employee> byEmployeeId = employeeRepository.findByEmployeeId("EMP-TEST-001");
        assertThat(byEmployeeId).isPresent();
        assertThat(byEmployeeId.get().getEmail()).isEqualTo("sample.user1@example.test");

        assertThat(employeeRepository.existsByEmailIgnoreCase("sample.user1@example.test")).isTrue();
        assertThat(employeeRepository.existsByEmployeeId("EMP-TEST-001")).isTrue();
    }

    @Test
    void shouldEnforceUniqueEmployeeIdConstraint() {
        employeeRepository.saveAndFlush(
                createSampleEmployee("EMP-TEST-DUP", "first.user@example.test")
        );

        Employee duplicateEmployeeId = createSampleEmployee("EMP-TEST-DUP", "second.user@example.test");

        assertThatThrownBy(() -> employeeRepository.saveAndFlush(duplicateEmployeeId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldEnforceUniqueEmailConstraint() {
        employeeRepository.saveAndFlush(
                createSampleEmployee("EMP-TEST-002", "duplicate.email@example.test")
        );

        Employee duplicateEmail = createSampleEmployee("EMP-TEST-003", "duplicate.email@example.test");

        assertThatThrownBy(() -> employeeRepository.saveAndFlush(duplicateEmail))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
