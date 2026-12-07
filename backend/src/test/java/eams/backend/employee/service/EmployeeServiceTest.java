package eams.backend.employee.service;

import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.exception.ResourceNotFoundException;
import eams.backend.hr.dto.HrEmployeeListResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    
    private static final String SAMPLE_EMPLOYEE_ID = "EMP-001";
    private static final String SAMPLE_NAME = "Sample Employee";
    private static final String SAMPLE_EMAIL = "sample.employee@example.test";
    private static final String SAMPLE_PHONE = "9876543210";
    private static final String SAMPLE_DEPARTMENT = "IT";
    private static final String SAMPLE_HASH = "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000";

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmployeeRepository employeeRepository;

    private EmployeeService employeeService;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        employeeService = new EmployeeService(employeeRepository, passwordEncoder);
    }

    @Test
    void shouldReturnSafeProfileWithoutPasswordDatabaseIdOrTimestampsAndRedactToString() {
        Instant now = Instant.parse("2026-12-02T10:00:00Z");
        Employee entity = Employee.builder()
                .id(42L)
                .employeeId(SAMPLE_EMPLOYEE_ID)
                .employeeName(SAMPLE_NAME)
                .email(SAMPLE_EMAIL)
                .phoneNumber(SAMPLE_PHONE)
                .department(SAMPLE_DEPARTMENT)
                .password(SAMPLE_HASH)
                .createdAt(now)
                .updatedAt(now)
                .build();

        when(employeeRepository.findByEmployeeId(SAMPLE_EMPLOYEE_ID)).thenReturn(Optional.of(entity));

        EmployeeResponse response = employeeService.getProfile("  " + SAMPLE_EMPLOYEE_ID + "  ");

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Employee profile fetched successfully");
        assertThat(response.employee()).isNotNull();
        assertThat(response.employee().employeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
        assertThat(response.employee().employeeName()).isEqualTo(SAMPLE_NAME);
        assertThat(response.employee().email()).isEqualTo(SAMPLE_EMAIL);
        assertThat(response.employee().phoneNumber()).isEqualTo(SAMPLE_PHONE);
        assertThat(response.employee().department()).isEqualTo(SAMPLE_DEPARTMENT);
        assertThat(response.employee().role()).isEqualTo(Role.EMPLOYEE);

        String responseRendered = response.toString();
        String profileRendered = response.employee().toString();
        assertThat(responseRendered).contains("[PROTECTED]");
        assertThat(responseRendered).doesNotContain(SAMPLE_EMAIL, SAMPLE_PHONE, SAMPLE_NAME, SAMPLE_EMPLOYEE_ID, SAMPLE_HASH);
        assertThat(profileRendered).contains("[PROTECTED]");
        assertThat(profileRendered).doesNotContain(SAMPLE_EMAIL, SAMPLE_PHONE, SAMPLE_NAME, SAMPLE_EMPLOYEE_ID, SAMPLE_DEPARTMENT);

        String json = jsonMapper.writeValueAsString(response);
        JsonNode root = jsonMapper.readTree(json);
        JsonNode employeeNode = root.get("employee");
        assertThat(employeeNode.has("password")).isFalse();
        assertThat(employeeNode.has("passwordHash")).isFalse();
        assertThat(employeeNode.has("id")).isFalse();
        assertThat(employeeNode.has("createdAt")).isFalse();
        assertThat(employeeNode.has("updatedAt")).isFalse();
        assertThat(json).doesNotContain(SAMPLE_HASH);

        verify(employeeRepository).findByEmployeeId(SAMPLE_EMPLOYEE_ID);
    }

    @Test
    void shouldThrowResourceNotFoundWhenEmployeeDoesNotExist() {
        when(employeeRepository.findByEmployeeId("EMP-MISSING")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> employeeService.getProfile("EMP-MISSING"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Employee profile not found");
    }

    @Test
    void shouldRejectNullAndBlankEmployeeIdsWithoutRepositoryAccess() {
        for (String invalidId : new String[]{null, "", "   "}) {
            assertThatThrownBy(() -> employeeService.getProfile(invalidId))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        verifyNoInteractions(employeeRepository);
    }

    @Test
    void shouldReturnSafeEmployeeDetailsForHrAndThrow404WhenMissing() {
        Employee entity = Employee.builder()
                .id(55L)
                .employeeId(SAMPLE_EMPLOYEE_ID)
                .employeeName(SAMPLE_NAME)
                .email(SAMPLE_EMAIL)
                .phoneNumber(SAMPLE_PHONE)
                .department(SAMPLE_DEPARTMENT)
                .password(SAMPLE_HASH)
                .role(Role.HR)
                .enabled(false)
                .build();
        when(employeeRepository.findByEmployeeId(SAMPLE_EMPLOYEE_ID)).thenReturn(Optional.of(entity));
        when(employeeRepository.findByEmployeeId("EMP-MISSING")).thenReturn(Optional.empty());

        EmployeeResponse response = employeeService.getEmployeeDetailsForHr("  " + SAMPLE_EMPLOYEE_ID + "  ");

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Employee details fetched successfully");
        assertThat(response.employee().role()).isEqualTo(Role.HR);
        assertThat(response.employee().enabled()).isFalse();

        assertThatThrownBy(() -> employeeService.getEmployeeDetailsForHr("EMP-MISSING"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Employee not found");
    }

    @Test
    void shouldPaginateNormalizeFiltersAndRedactListToStringForHrDirectory() {
        Employee entity = Employee.builder()
                .id(55L)
                .employeeId(SAMPLE_EMPLOYEE_ID)
                .employeeName(SAMPLE_NAME)
                .email(SAMPLE_EMAIL)
                .phoneNumber(SAMPLE_PHONE)
                .department(SAMPLE_DEPARTMENT)
                .password(SAMPLE_HASH)
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build();
        PageRequest expectedPageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "employeeId"));
        when(employeeRepository.searchEmployees("sample", "it", Role.EMPLOYEE, true, expectedPageable))
                .thenReturn(new PageImpl<>(List.of(entity), expectedPageable, 1L));

        HrEmployeeListResponse response = employeeService.getEmployeesForHr(
                "  Sample ", " IT ", Role.EMPLOYEE, true, 0, 10);

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Employees fetched successfully");
        assertThat(response.employees()).hasSize(1);
        assertThat(response.employees().get(0).employeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
        assertThat(response.totalElements()).isEqualTo(1L);
        assertThat(response.totalPages()).isEqualTo(1);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.hasPrevious()).isFalse();
        assertThat(response.toString()).contains("[PROTECTED").doesNotContain(SAMPLE_EMAIL, SAMPLE_HASH);

        assertThatThrownBy(() -> employeeService.getEmployeesForHr(null, null, null, null, -1, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> employeeService.getEmployeesForHr(null, null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> employeeService.getEmployeesForHr(null, null, null, null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
