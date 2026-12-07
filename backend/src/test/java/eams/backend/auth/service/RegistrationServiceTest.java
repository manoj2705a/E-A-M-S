package eams.backend.auth.service;

import eams.backend.auth.dto.RegisterRequest;
import eams.backend.auth.dto.RegisterResponse;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.exception.DuplicateResourceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private RegistrationService registrationService;

    @BeforeEach
    void setUp() {
        registrationService = new RegistrationService(employeeRepository, passwordEncoder);
    }

    @Test
    void shouldRegisterEmployeeNormalizeFieldsAndHashPassword() {
        RegisterRequest request = new RegisterRequest(
                "  Sample Employee  ",
                "  EMP-REG-001  ",
                "  Sample.Register@Example.Test  ",
                "  +15550100200  ",
                "  Engineering  ",
                "StrongPass#2026"
        );
        String hashedPassword = "$2a$10$encodedBcryptHashValueForTestingOnly00000000000000";

        when(employeeRepository.existsByEmployeeId("EMP-REG-001")).thenReturn(false);
        when(employeeRepository.existsByEmailIgnoreCase("sample.register@example.test")).thenReturn(false);
        when(passwordEncoder.encode("StrongPass#2026")).thenReturn(hashedPassword);

        RegisterResponse response = registrationService.register(request);

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Employee registered successfully");

        ArgumentCaptor<Employee> employeeCaptor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository).save(employeeCaptor.capture());

        Employee saved = employeeCaptor.getValue();
        assertThat(saved.getEmployeeName()).isEqualTo("Sample Employee");
        assertThat(saved.getEmployeeId()).isEqualTo("EMP-REG-001");
        assertThat(saved.getEmail()).isEqualTo("sample.register@example.test");
        assertThat(saved.getPhoneNumber()).isEqualTo("+15550100200");
        assertThat(saved.getDepartment()).isEqualTo("Engineering");
        assertThat(saved.getPassword()).isEqualTo(hashedPassword);
        assertThat(saved.getPassword()).isNotEqualTo("StrongPass#2026");
        assertThat(saved.getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(saved.isEnabled()).isTrue();

        verify(passwordEncoder).encode("StrongPass#2026");
    }

    @Test
    void shouldRejectDuplicateEmployeeIdBeforeEncodingOrSaving() {
        RegisterRequest request = new RegisterRequest(
                "Sample Employee",
                "  EMP-DUP-001 ",
                "sample@example.test",
                "+15550100200",
                "IT",
                "StrongPass#2026"
        );

        when(employeeRepository.existsByEmployeeId("EMP-DUP-001")).thenReturn(true);

        assertThatThrownBy(() -> registrationService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Employee ID is already registered");

        verifyNoInteractions(passwordEncoder);
        verifyNoMoreInteractions(employeeRepository);
    }

    @Test
    void shouldRejectDuplicateEmailCaseInsensitivelyBeforeEncodingOrSaving() {
        RegisterRequest request = new RegisterRequest(
                "Sample Employee",
                "EMP-NEW-002",
                "  DUP.USER@EXAMPLE.TEST  ",
                "+15550100200",
                "IT",
                "StrongPass#2026"
        );

        when(employeeRepository.existsByEmployeeId("EMP-NEW-002")).thenReturn(false);
        when(employeeRepository.existsByEmailIgnoreCase("dup.user@example.test")).thenReturn(true);

        assertThatThrownBy(() -> registrationService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Email is already registered");

        verifyNoInteractions(passwordEncoder);
        verifyNoMoreInteractions(employeeRepository);
    }

    @Test
    void shouldRejectNullRegistrationRequest() {
        assertThatThrownBy(() -> registrationService.register(null))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(employeeRepository, passwordEncoder);
    }
}
