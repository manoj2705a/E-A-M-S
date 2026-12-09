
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

import io.jsonwebtoken.JwtException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";
    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final EmployeeRepository employeeRepository;
    private final TokenRevocationService tokenRevocationService;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            EmployeeRepository employeeRepository,
            TokenRevocationService tokenRevocationService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.employeeRepository = employeeRepository;
        this.tokenRevocationService = tokenRevocationService;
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
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            normalizedEmail, request.password())
            );
        } catch (AuthenticationException ex) {
            String causeType = ex.getCause() != null ? ex.getCause().getClass().getSimpleName() : "none";
            log.warn("Authentication failed during login (exception={}, cause={})",
                    ex.getClass().getSimpleName(), causeType);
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
                employee.getDepartment(),
                employee.getRole() != null ? employee.getRole() : Role.EMPLOYEE
        );

        return LoginResponse.success(accessToken, expiresInSeconds, employeeSummary);
    }

    /**
     * Revokes the caller's active Bearer JWT so it can no longer access protected endpoints.
     */
    public LogoutResponse logout(String authorizationHeader) {
        String token = extractBearerToken(authorizationHeader);

        if (token == null) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        try {
            tokenRevocationService.revokeToken(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        return LogoutResponse.loggedOut();
    }

    private static String extractBearerToken(String authorizationHeader) {
        if (authorizationHeader == null
                || authorizationHeader.length() <= BEARER_PREFIX.length()
                || !authorizationHeader.regionMatches(
                        true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }

        String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();

        return token.isEmpty() ? null : token;
    }
}
