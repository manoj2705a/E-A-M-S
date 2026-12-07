package eams.backend.auth.service;

import eams.backend.auth.dto.LoginRequest;
import eams.backend.auth.dto.LoginResponse;
import eams.backend.auth.dto.LogoutResponse;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.auth.security.JwtService;
import eams.backend.auth.security.TokenRevocationService;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import io.jsonwebtoken.ExpiredJwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eams.backend.employee.entity.Role;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String SAMPLE_EMPLOYEE_ID = "EMP-AUTH-001";
    private static final String SAMPLE_EMAIL = "sample.auth@example.test";
    private static final String SAMPLE_RAW_PASSWORD = "SamplePassword#2026";
    private static final String SAMPLE_TOKEN = "eyJhbGciOiJIUzI1NiJ9.samplePayload.sampleSignature";

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtService jwtService;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private TokenRevocationService tokenRevocationService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                authenticationManager,
                jwtService,
                employeeRepository,
                tokenRevocationService
        );
    }

    private Employee sampleEmployee() {
        return Employee.builder()
                .id(1L)
                .employeeId(SAMPLE_EMPLOYEE_ID)
                .employeeName("Sample Auth User")
                .email(SAMPLE_EMAIL)
                .phoneNumber("+15550100123")
                .department("Engineering")
                .role(Role.EMPLOYEE)
                .password("$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000")
                .build();
    }

    private Authentication authenticatedTokenForSampleEmployee() {
        EmployeeUserDetails principal = new EmployeeUserDetails(
                SAMPLE_EMPLOYEE_ID,
                SAMPLE_EMAIL,
                "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000",
                Role.EMPLOYEE
        );
        principal.eraseCredentials();
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    @Test
    void shouldLoginSuccessfullyAndReturnSafeLoginResponse() {
        Employee employee = sampleEmployee();
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authenticatedTokenForSampleEmployee());
        when(employeeRepository.findByEmployeeId(SAMPLE_EMPLOYEE_ID)).thenReturn(Optional.of(employee));
        when(jwtService.generateToken(SAMPLE_EMPLOYEE_ID)).thenReturn(SAMPLE_TOKEN);
        when(jwtService.getExpirationSeconds()).thenReturn(1800L);

        LoginResponse response = authService.login(new LoginRequest(SAMPLE_EMAIL, SAMPLE_RAW_PASSWORD));

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Login successful");
        assertThat(response.accessToken()).isEqualTo(SAMPLE_TOKEN);
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(1800L);

        assertThat(response.employee()).isNotNull();
        assertThat(response.employee().employeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
        assertThat(response.employee().employeeName()).isEqualTo("Sample Auth User");
        assertThat(response.employee().email()).isEqualTo(SAMPLE_EMAIL);
        assertThat(response.employee().department()).isEqualTo("Engineering");
        assertThat(response.employee().role()).isEqualTo(Role.EMPLOYEE);

        InOrder order = inOrder(authenticationManager, employeeRepository, jwtService);
        order.verify(authenticationManager).authenticate(any(Authentication.class));
        order.verify(employeeRepository).findByEmployeeId(SAMPLE_EMPLOYEE_ID);
        order.verify(jwtService).generateToken(SAMPLE_EMPLOYEE_ID);
        order.verify(jwtService).getExpirationSeconds();
    }

    @Test
    void shouldTrimEmailWhitespaceAndPreserveMixedCaseWithoutModifyingPassword() {
        Employee employee = sampleEmployee();
        String untrimmedMixedEmail = "  SaMpLe.AuTh@ExAmPlE.tEsT  ";
        String passwordWithSpaces = "  Pass With Spaces#2026  ";

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authenticatedTokenForSampleEmployee());
        when(employeeRepository.findByEmployeeId(SAMPLE_EMPLOYEE_ID)).thenReturn(Optional.of(employee));
        when(jwtService.generateToken(SAMPLE_EMPLOYEE_ID)).thenReturn(SAMPLE_TOKEN);
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);

        LoginResponse response = authService.login(new LoginRequest(untrimmedMixedEmail, passwordWithSpaces));

        ArgumentCaptor<Authentication> authCaptor = ArgumentCaptor.forClass(Authentication.class);
        verify(authenticationManager).authenticate(authCaptor.capture());

        Authentication submitted = authCaptor.getValue();
        assertThat(submitted.getName()).isEqualTo("SaMpLe.AuTh@ExAmPlE.tEsT");
        assertThat(submitted.getCredentials()).isEqualTo(passwordWithSpaces);
        assertThat(response.employee().email()).isEqualTo(SAMPLE_EMAIL);
    }

    @Test
    void shouldRejectWrongPasswordAndUnknownEmailWithIdenticalGenericMessage() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"))
                .thenThrow(new UsernameNotFoundException("Invalid credentials"));

        Throwable wrongPasswordError = catchBadCredentials(new LoginRequest(SAMPLE_EMAIL, "WrongPassword#2026"));
        Throwable unknownEmailError = catchBadCredentials(new LoginRequest("missing@example.test", SAMPLE_RAW_PASSWORD));

        assertThat(wrongPasswordError.getMessage()).isEqualTo("Invalid email or password");
        assertThat(unknownEmailError.getMessage()).isEqualTo("Invalid email or password");
        assertThat(wrongPasswordError.getMessage()).isEqualTo(unknownEmailError.getMessage());

        verifyNoInteractions(employeeRepository, jwtService);
    }

    @Test
    void shouldRejectNullLoginRequest() {
        assertThatThrownBy(() -> authService.login(null))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(authenticationManager, employeeRepository, jwtService);
    }

    @Test
    void shouldRejectNullAndBlankEmailOrPasswordWithoutCallingAuthOrRepositories() {
        String[] invalidValues = {null, "", "   "};

        for (String invalidEmail : invalidValues) {
            assertThatThrownBy(() -> authService.login(new LoginRequest(invalidEmail, SAMPLE_RAW_PASSWORD)))
                    .isInstanceOf(BadCredentialsException.class)
                    .hasMessage("Invalid email or password");
        }

        for (String invalidPassword : invalidValues) {
            assertThatThrownBy(() -> authService.login(new LoginRequest(SAMPLE_EMAIL, invalidPassword)))
                    .isInstanceOf(BadCredentialsException.class)
                    .hasMessage("Invalid email or password");
        }

        verifyNoInteractions(authenticationManager, employeeRepository, jwtService);
    }

    @Test
    void shouldRejectUnexpectedOrUnauthenticatedPrincipal() {
        Authentication unauthenticated = mock(Authentication.class);
        when(unauthenticated.isAuthenticated()).thenReturn(false);

        Authentication unexpectedPrincipal = UsernamePasswordAuthenticationToken.authenticated(
                "unexpected-string-principal",
                null,
                java.util.List.of()
        );

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(null)
                .thenReturn(unauthenticated)
                .thenReturn(unexpectedPrincipal);

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> authService.login(new LoginRequest(SAMPLE_EMAIL, SAMPLE_RAW_PASSWORD)))
                    .isInstanceOf(BadCredentialsException.class)
                    .hasMessage("Invalid email or password");
        }

        verifyNoInteractions(employeeRepository, jwtService);
    }

    @Test
    void shouldRejectWhenEmployeeRecordIsMissingAfterAuthentication() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authenticatedTokenForSampleEmployee());
        when(employeeRepository.findByEmployeeId(SAMPLE_EMPLOYEE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest(SAMPLE_EMAIL, SAMPLE_RAW_PASSWORD)))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");

        verify(employeeRepository).findByEmployeeId(SAMPLE_EMPLOYEE_ID);
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldLogoutSuccessfullyByRevokingBearerToken() {
        LogoutResponse response = authService.logout("bearer  " + SAMPLE_TOKEN + " ");

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Logout successful");
        verify(tokenRevocationService).revokeToken(SAMPLE_TOKEN);
    }

    @Test
    void shouldRejectMissingMalformedOrExpiredAuthorizationHeaderOnLogout() {
        String[] invalidHeaders = {null, "", "Basic dXNlcjpwYXNz", "Bearer", "Bearer   "};
        for (String invalidHeader : invalidHeaders) {
            assertThatThrownBy(() -> authService.logout(invalidHeader))
                    .isInstanceOf(BadCredentialsException.class)
                    .hasMessage("Invalid email or password");
        }
        verifyNoInteractions(tokenRevocationService);

        doThrow(new ExpiredJwtException(null, null, "Expired"))
                .when(tokenRevocationService).revokeToken(SAMPLE_TOKEN);

        assertThatThrownBy(() -> authService.logout("Bearer " + SAMPLE_TOKEN))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void shouldReturnHrRoleInLoginResponseForHrUser() {
        Employee hrEmployee = Employee.builder()
                .id(2L)
                .employeeId("EMP-HR-001")
                .employeeName("HR Admin")
                .email("hr@example.test")
                .phoneNumber("+15550100999")
                .department("HR")
                .password("$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000")
                .role(Role.HR)
                .enabled(true)
                .build();
        EmployeeUserDetails hrPrincipal = EmployeeUserDetails.fromEmployee(hrEmployee);
        hrPrincipal.eraseCredentials();
        Authentication hrAuth = UsernamePasswordAuthenticationToken.authenticated(
                hrPrincipal, null, hrPrincipal.getAuthorities());

        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(hrAuth);
        when(employeeRepository.findByEmployeeId("EMP-HR-001")).thenReturn(Optional.of(hrEmployee));
        when(jwtService.generateToken("EMP-HR-001")).thenReturn(SAMPLE_TOKEN);
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);

        LoginResponse response = authService.login(new LoginRequest("hr@example.test", SAMPLE_RAW_PASSWORD));

        assertThat(response.employee().role()).isEqualTo(Role.HR);
    }

    private Throwable catchBadCredentials(LoginRequest request) {
        try {
            authService.login(request);
            throw new AssertionError("Expected BadCredentialsException");
        } catch (BadCredentialsException ex) {
            return ex;
        }
    }
}
