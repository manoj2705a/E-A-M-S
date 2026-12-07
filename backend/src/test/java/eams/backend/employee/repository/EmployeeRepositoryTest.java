package eams.backend.employee.repository;

import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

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
        assertThat(saved.getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(saved.isEnabled()).isTrue();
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

    @Test
    void shouldPersistExplicitHrRoleAndDisabledStatus() {
        Employee hrDisabled = Employee.builder()
                .employeeId("EMP-HR-001")
                .employeeName("HR Admin")
                .email("hr.admin@example.test")
                .phoneNumber("+15550100002")
                .department("HR")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.HR)
                .enabled(false)
                .build();

        Employee saved = employeeRepository.saveAndFlush(hrDisabled);

        assertThat(saved.getRole()).isEqualTo(Role.HR);
        assertThat(saved.isEnabled()).isFalse();
    }

    @Test
    void shouldFetchAccountCountsForEmptyAndPopulatedEmployeeTable() {
        EmployeeAccountCounts emptyCounts = employeeRepository.fetchAccountCounts();
        assertThat(emptyCounts.totalEmployees()).isZero();
        assertThat(emptyCounts.enabledEmployees()).isZero();
        assertThat(emptyCounts.disabledEmployees()).isZero();

        employeeRepository.saveAndFlush(createSampleEmployee("EMP-CNT-1", "cnt1@example.test"));
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-CNT-2")
                .employeeName("HR Enabled")
                .email("cnt2@example.test")
                .phoneNumber("+15550100003")
                .department("HR")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.HR)
                .enabled(true)
                .build());
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-CNT-3")
                .employeeName("Disabled User")
                .email("cnt3@example.test")
                .phoneNumber("+15550100004")
                .department("Finance")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.EMPLOYEE)
                .enabled(false)
                .build());

        EmployeeAccountCounts populatedCounts = employeeRepository.fetchAccountCounts();
        assertThat(populatedCounts.totalEmployees()).isEqualTo(3L);
        assertThat(populatedCounts.enabledEmployees()).isEqualTo(2L);
        assertThat(populatedCounts.disabledEmployees()).isEqualTo(1L);
    }

    @Test
    void shouldSearchFilterAndPaginateEmployeesWithSqlWildcardSafety() {
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-SRCH-01")
                .employeeName("Alice Engineering")
                .email("alice@example.test")
                .phoneNumber("+15550100011")
                .department("Engineering")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-SRCH-02")
                .employeeName("Bob Finance")
                .email("bob@example.test")
                .phoneNumber("+15550100012")
                .department("Finance")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.EMPLOYEE)
                .enabled(false)
                .build());
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("HR-SRCH-03")
                .employeeName("Carol HR")
                .email("carol@example.test")
                .phoneNumber("+15550100013")
                .department("HR")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.HR)
                .enabled(true)
                .build());

        PageRequest page0Size2 = PageRequest.of(0, 2, Sort.by(Sort.Direction.ASC, "employeeId"));
        Page<Employee> allPage0 = employeeRepository.searchEmployees(null, null, null, null, page0Size2);
        assertThat(allPage0.getTotalElements()).isEqualTo(3L);
        assertThat(allPage0.getTotalPages()).isEqualTo(2);
        assertThat(allPage0.getContent()).extracting(Employee::getEmployeeId)
                .containsExactly("EMP-SRCH-01", "EMP-SRCH-02");

        Page<Employee> searchAlice = employeeRepository.searchEmployees("alice", null, null, null, page0Size2);
        assertThat(searchAlice.getContent()).extracting(Employee::getEmployeeId)
                .containsExactly("EMP-SRCH-01");

        Page<Employee> filterDisabled = employeeRepository.searchEmployees(null, "finance", Role.EMPLOYEE, false, page0Size2);
        assertThat(filterDisabled.getContent()).extracting(Employee::getEmployeeId)
                .containsExactly("EMP-SRCH-02");

        Page<Employee> wildcardSearch = employeeRepository.searchEmployees("%", null, null, null, page0Size2);
        assertThat(wildcardSearch.getContent()).isEmpty();
    }
}
