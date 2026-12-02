package eams.backend.auth.service;

import eams.backend.auth.dto.LoginRequest;
import eams.backend.auth.dto.LoginResponse;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.auth.security.JwtService;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.repository.EmployeeRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service handling employee authentication and JWT issuance on login.
 */
@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final EmployeeRepository employeeRepository;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            EmployeeRepository employeeRepository) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.employeeRepository = employeeRepository;
    }

    /**
     * Authenticates an employee using email and password and issues a signed JWT access token.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Login request must not be null.");
        }
        if (request.email() == null || request.email().isBlank()
                || request.password() == null || request.password().isBlank()) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        String normalizedEmail = request.email().trim();
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(normalizedEmail, request.password())
            );
        } catch (AuthenticationException ex) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof EmployeeUserDetails userDetails)) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        String employeeId = userDetails.getEmployeeId();
        if (employeeId == null || employeeId.isBlank()) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        Employee employee = employeeRepository.findByEmployeeId(employeeId)
                .orElseThrow(() -> new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE));

        String accessToken = jwtService.generateToken(employee.getEmployeeId());
        long expiresInSeconds = jwtService.getExpirationSeconds();

        LoginResponse.EmployeeSummary employeeSummary = new LoginResponse.EmployeeSummary(
                employee.getEmployeeId(),
                employee.getEmployeeName(),
                employee.getEmail(),
                employee.getDepartment()
        );

        return LoginResponse.success(accessToken, expiresInSeconds, employeeSummary);
    }
}
