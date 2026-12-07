package eams.backend.auth.security;

import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class EmployeeUserDetailsServiceTest {

    private static final String SAMPLE_EMPLOYEE_ID = "EMP-UDS-001";
    private static final String SAMPLE_EMAIL = "sample.uds@example.test";
    private static final String SAMPLE_RAW_PASSWORD = "SamplePassword#2026";

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private EmployeeUserDetailsService employeeUserDetailsService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthenticationManager authenticationManager;

    private String encodedPassword;

    @BeforeEach
    void setUp() {
        employeeRepository.deleteAll();
        encodedPassword = passwordEncoder.encode(SAMPLE_RAW_PASSWORD);
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId(SAMPLE_EMPLOYEE_ID)
                .employeeName("Sample Test User")
                .email(SAMPLE_EMAIL)
                .phoneNumber("+15550100099")
                .department("IT")
                .password(encodedPassword)
                .build());
    }

    @AfterEach
    void tearDown() {
        employeeRepository.deleteAll();
    }

    @Test
    void shouldRegisterEmployeeUserDetailsServiceAsActiveUserDetailsServiceBean() {
        assertThat(userDetailsService).isInstanceOf(EmployeeUserDetailsService.class);
    }

    @Test
    void shouldLoadExistingEmployeeByExactEmail() {
        UserDetails userDetails = employeeUserDetailsService.loadUserByUsername(SAMPLE_EMAIL);

        assertThat(userDetails).isInstanceOf(EmployeeUserDetails.class);
        EmployeeUserDetails employeeDetails = (EmployeeUserDetails) userDetails;
        assertThat(employeeDetails.getEmployeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
        assertThat(employeeDetails.getUsername()).isEqualTo(SAMPLE_EMAIL);
        assertThat(employeeDetails.getPassword()).isEqualTo(encodedPassword);
        assertThat(passwordEncoder.matches(SAMPLE_RAW_PASSWORD, employeeDetails.getPassword())).isTrue();
    }

    @Test
    void shouldLoadEmployeeCaseInsensitivelyAndWithTrimmedWhitespace() {
        UserDetails upperCase = employeeUserDetailsService.loadUserByUsername("SAMPLE.UDS@EXAMPLE.TEST");
        UserDetails withWhitespace = employeeUserDetailsService.loadUserByUsername("  Sample.Uds@example.test  ");

        assertThat(upperCase.getUsername()).isEqualTo(SAMPLE_EMAIL);
        assertThat(withWhitespace.getUsername()).isEqualTo(SAMPLE_EMAIL);
    }

    @Test
    void shouldRejectUnknownNullAndBlankUsernamesWithGenericMessage() {
        String unknownEmail = "unknown.user@example.test";

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByUsername(unknownEmail))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials")
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(unknownEmail));

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByUsername(null))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials");

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByUsername(""))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials");

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByUsername("   "))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials");
    }

    @Test
    void shouldAssignImmutableRoleEmployeeAuthorityAndEnabledAccountFlags() {
        UserDetails userDetails = employeeUserDetailsService.loadUserByUsername(SAMPLE_EMAIL);

        Collection<? extends GrantedAuthority> authorities = userDetails.getAuthorities();
        assertThat(authorities).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_EMPLOYEE");
        assertThatThrownBy(authorities::clear).isInstanceOf(UnsupportedOperationException.class);

        assertThat(userDetails.isAccountNonExpired()).isTrue();
        assertThat(userDetails.isAccountNonLocked()).isTrue();
        assertThat(userDetails.isCredentialsNonExpired()).isTrue();
        assertThat(userDetails.isEnabled()).isTrue();
    }

    @Test
    void shouldProtectPasswordHashAndEmailInToStringAndEraseCredentials() {
        EmployeeUserDetails userDetails = (EmployeeUserDetails) employeeUserDetailsService.loadUserByUsername(SAMPLE_EMAIL);

        String rendered = userDetails.toString();
        assertThat(rendered).contains("username=[PROTECTED]");
        assertThat(rendered).contains("password=[PROTECTED]");
        assertThat(rendered).doesNotContain(encodedPassword);
        assertThat(rendered).doesNotContain(SAMPLE_EMAIL);
        assertThat(rendered).doesNotContain(SAMPLE_RAW_PASSWORD);

        userDetails.eraseCredentials();
        assertThat(userDetails.getPassword()).isNull();
    }

    @Test
    void shouldAuthenticateValidCredentialsViaAuthenticationManagerAndEraseCredentials() {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken("  SAMPLE.UDS@example.test ", SAMPLE_RAW_PASSWORD)
        );

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isInstanceOf(EmployeeUserDetails.class);

        EmployeeUserDetails principal = (EmployeeUserDetails) authentication.getPrincipal();
        assertThat(principal.getEmployeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
        assertThat(principal.getUsername()).isEqualTo(SAMPLE_EMAIL);
        assertThat(principal.getPassword()).isNull();
    }

    @Test
    void shouldRejectWrongPasswordAndUnknownUserEquallyViaAuthenticationManager() {
        assertThatThrownBy(() -> authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(SAMPLE_EMAIL, "WrongPassword#2026")
        ))
                .isInstanceOf(BadCredentialsException.class)
                .satisfies(wrongPassEx -> assertThatThrownBy(() -> authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken("nonexistent@example.test", SAMPLE_RAW_PASSWORD)
                ))
                        .isInstanceOf(BadCredentialsException.class)
                        .satisfies(unknownEx -> assertThat(unknownEx.getMessage()).isEqualTo(wrongPassEx.getMessage())));
    }

    @Test
    void shouldLoadEmployeeByEmployeeIdIncludingWhitespaceTrimming() {
        EmployeeUserDetails exact = employeeUserDetailsService.loadUserByEmployeeId(SAMPLE_EMPLOYEE_ID);
        EmployeeUserDetails trimmed = employeeUserDetailsService.loadUserByEmployeeId("  " + SAMPLE_EMPLOYEE_ID + "  ");

        assertThat(exact.getEmployeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
        assertThat(exact.getUsername()).isEqualTo(SAMPLE_EMAIL);
        assertThat(exact.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_EMPLOYEE");

        assertThat(trimmed.getEmployeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
        assertThat(trimmed.getUsername()).isEqualTo(SAMPLE_EMAIL);
    }

    @Test
    void shouldRejectNullBlankAndUnknownEmployeeIdWithGenericMessage() {
        String unknownEmployeeId = "EMP-UNKNOWN-999";

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByEmployeeId(unknownEmployeeId))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials")
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(unknownEmployeeId));

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByEmployeeId(null))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials");

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByEmployeeId(""))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials");

        assertThatThrownBy(() -> employeeUserDetailsService.loadUserByEmployeeId("   "))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Invalid credentials");
    }

    @Test
    void shouldLoadHrRoleDynamicallyFromDatabase() {
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-HR-UDS")
                .employeeName("HR User")
                .email("hr.uds@example.test")
                .phoneNumber("+15550100077")
                .department("HR")
                .password(encodedPassword)
                .role(Role.HR)
                .enabled(true)
                .build());

        EmployeeUserDetails byEmail = (EmployeeUserDetails) employeeUserDetailsService.loadUserByUsername("hr.uds@example.test");
        EmployeeUserDetails byId = employeeUserDetailsService.loadUserByEmployeeId("EMP-HR-UDS");

        assertThat(byEmail.getRole()).isEqualTo(Role.HR);
        assertThat(byEmail.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_HR");
        assertThat(byId.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_HR");
        assertThat(byEmail.isEnabled()).isTrue();
    }

    @Test
    void shouldRejectDisabledEmployeeDuringAuthentication() {
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-DISABLED-UDS")
                .employeeName("Disabled User")
                .email("disabled.uds@example.test")
                .phoneNumber("+15550100066")
                .department("IT")
                .password(encodedPassword)
                .role(Role.EMPLOYEE)
                .enabled(false)
                .build());

        UserDetails loaded = employeeUserDetailsService.loadUserByUsername("disabled.uds@example.test");
        assertThat(loaded.isEnabled()).isFalse();

        assertThatThrownBy(() -> authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken("disabled.uds@example.test", SAMPLE_RAW_PASSWORD)
        )).isInstanceOf(DisabledException.class);
    }
}
