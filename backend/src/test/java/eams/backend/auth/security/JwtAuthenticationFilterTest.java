package eams.backend.auth.security;

import eams.backend.employee.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eams.backend.employee.entity.Role;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final String SAMPLE_EMPLOYEE_ID = "EMP-FLT-001";
    private static final String SAMPLE_EMAIL = "sample.filter@example.test";
    private static final String SAMPLE_TOKEN = "eyJhbGciOiJIUzI1NiJ9.samplePayload.sampleSignature";

    @Mock
    private JwtService jwtService;

    @Mock
    private EmployeeUserDetailsService employeeUserDetailsService;

    @Mock
    private TokenRevocationService tokenRevocationService;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        filter = new JwtAuthenticationFilter(jwtService, employeeUserDetailsService, tokenRevocationService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private EmployeeUserDetails sampleUserDetails() {
        return new EmployeeUserDetails(
                SAMPLE_EMPLOYEE_ID,
                SAMPLE_EMAIL,
                "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000",
                Role.EMPLOYEE
        );
    }

    private Claims claimsWithSubject(String subject) {
        return Jwts.claims().subject(subject).build();
    }

    @Test
    void shouldContinueUnauthenticatedWhenAuthorizationHeaderIsMissing() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(jwtService, employeeUserDetailsService);
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldIgnoreBasicAuthorizationAndEmptyOrMalformedBearerHeaders() throws ServletException, IOException {
        String[] ignoredHeaders = {
                "Basic dXNlcjpwYXNz",
                "Bearer",
                "Bearer ",
                "Bearer    ",
                "Bearer" + SAMPLE_TOKEN
        };

        for (String header : ignoredHeaders) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
            request.addHeader(HttpHeaders.AUTHORIZATION, header);
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request, response, chain);

            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        }

        verifyNoInteractions(jwtService, employeeUserDetailsService);
    }

    @Test
    void shouldAuthenticateValidBearerTokenCaseInsensitivelyAndEraseCredentials() throws ServletException, IOException {
        String[] prefixes = {"Bearer ", "bearer ", "BEARER "};

        for (String prefix : prefixes) {
            SecurityContextHolder.clearContext();
            EmployeeUserDetails userDetails = sampleUserDetails();
            when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(claimsWithSubject(SAMPLE_EMPLOYEE_ID));
            when(employeeUserDetailsService.loadUserByEmployeeId(SAMPLE_EMPLOYEE_ID)).thenReturn(userDetails);

            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
            request.addHeader(HttpHeaders.AUTHORIZATION, prefix + " " + SAMPLE_TOKEN + " ");
            request.setRemoteAddr("127.0.0.1");
            MockHttpServletResponse response = new MockHttpServletResponse();
            FilterChain chain = mock(FilterChain.class);

            filter.doFilter(request, response, chain);

            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            assertThat(authentication).isInstanceOf(UsernamePasswordAuthenticationToken.class);
            assertThat(authentication.isAuthenticated()).isTrue();
            assertThat(authentication.getCredentials()).isNull();
            assertThat(authentication.getDetails()).isInstanceOf(WebAuthenticationDetails.class);
            assertThat(authentication.getAuthorities())
                    .extracting(Object::toString)
                    .containsExactly("ROLE_EMPLOYEE");

            assertThat(authentication.getPrincipal()).isInstanceOf(EmployeeUserDetails.class);
            EmployeeUserDetails principal = (EmployeeUserDetails) authentication.getPrincipal();
            assertThat(principal.getEmployeeId()).isEqualTo(SAMPLE_EMPLOYEE_ID);
            assertThat(principal.getPassword()).isNull();

            verify(chain).doFilter(request, response);
        }
    }

    @Test
    void shouldClearContextAndContinueOnExpiredMalformedOrTamperedJwt() throws ServletException, IOException {
        RuntimeException[] jwtExceptions = {
                new ExpiredJwtException(null, null, "Token expired"),
                new MalformedJwtException("Malformed token"),
                new SignatureException("Invalid signature")
        };

        for (RuntimeException jwtException : jwtExceptions) {
            doThrow(jwtException).when(jwtService).parseAndValidateClaims(SAMPLE_TOKEN);

            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
            MockHttpServletResponse response = new MockHttpServletResponse();
            FilterChain chain = mock(FilterChain.class);

            filter.doFilter(request, response, chain);

            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            verify(chain).doFilter(request, response);
        }

        verifyNoInteractions(employeeUserDetailsService);
    }

    @Test
    void shouldClearContextAndContinueWhenTokenIsRevoked() throws ServletException, IOException {
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(claimsWithSubject(SAMPLE_EMPLOYEE_ID));
        when(tokenRevocationService.isTokenRevoked(SAMPLE_TOKEN)).thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(employeeUserDetailsService);
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldClearContextAndContinueWhenEmployeeIdIsUnknown() throws ServletException, IOException {
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(claimsWithSubject(SAMPLE_EMPLOYEE_ID));
        when(employeeUserDetailsService.loadUserByEmployeeId(SAMPLE_EMPLOYEE_ID))
                .thenThrow(new UsernameNotFoundException("Invalid credentials"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldPropagateUnexpectedDataAccessExceptionFromEmployeeLookup() {
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(claimsWithSubject(SAMPLE_EMPLOYEE_ID));
        when(employeeUserDetailsService.loadUserByEmployeeId(SAMPLE_EMPLOYEE_ID))
                .thenThrow(new DataAccessResourceFailureException("Simulated DB outage"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        assertThatThrownBy(() -> filter.doFilter(request, response, chain))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void shouldPreserveExistingAuthenticatedContextWithoutCallingServices() throws ServletException, IOException {
        Authentication existingAuth = UsernamePasswordAuthenticationToken.authenticated(
                sampleUserDetails(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
        );
        SecurityContextHolder.getContext().setAuthentication(existingAuth);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existingAuth);
        verifyNoInteractions(jwtService, employeeUserDetailsService);
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldReplaceAnonymousAuthenticationWithValidJwtAuthentication() throws ServletException, IOException {
        AnonymousAuthenticationToken anonymous = new AnonymousAuthenticationToken(
                "anonKey",
                "anonymousUser",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))
        );
        SecurityContextHolder.getContext().setAuthentication(anonymous);

        EmployeeUserDetails userDetails = sampleUserDetails();
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(claimsWithSubject(SAMPLE_EMPLOYEE_ID));
        when(employeeUserDetailsService.loadUserByEmployeeId(SAMPLE_EMPLOYEE_ID)).thenReturn(userDetails);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/profile");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        assertThat(current).isInstanceOf(UsernamePasswordAuthenticationToken.class);
        assertThat(current.getPrincipal()).isSameAs(userDetails);
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldSkipOnlyPublicAuthPostEndpoints() throws ServletException, IOException {
        MockHttpServletRequest postLogin = new MockHttpServletRequest("POST", "/api/auth/login");
        postLogin.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse loginResponse = new MockHttpServletResponse();
        FilterChain loginChain = mock(FilterChain.class);

        filter.doFilter(postLogin, loginResponse, loginChain);
        verify(loginChain).doFilter(postLogin, loginResponse);

        MockHttpServletRequest postRegister = new MockHttpServletRequest("POST", "/api/auth/register");
        postRegister.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse registerResponse = new MockHttpServletResponse();
        FilterChain registerChain = mock(FilterChain.class);

        filter.doFilter(postRegister, registerResponse, registerChain);
        verify(registerChain).doFilter(postRegister, registerResponse);
        verifyNoInteractions(jwtService, employeeUserDetailsService);

        MockHttpServletRequest getLogin = new MockHttpServletRequest("GET", "/api/auth/login");
        MockHttpServletRequest getRegister = new MockHttpServletRequest("GET", "/api/auth/register");
        MockHttpServletRequest postLogout = new MockHttpServletRequest("POST", "/api/auth/logout");
        MockHttpServletRequest getProfile = new MockHttpServletRequest("GET", "/api/employees/profile");

        assertThat(filter.shouldNotFilter(postLogin)).isTrue();
        assertThat(filter.shouldNotFilter(postRegister)).isTrue();
        assertThat(filter.shouldNotFilter(getLogin)).isFalse();
        assertThat(filter.shouldNotFilter(getRegister)).isFalse();
        assertThat(filter.shouldNotFilter(postLogout)).isFalse();
        assertThat(filter.shouldNotFilter(getProfile)).isFalse();
    }

    @Test
    void shouldAuthenticateHrRoleAndRejectDisabledAccountOnJwtRequest() throws ServletException, IOException {
        EmployeeUserDetails hrUser = new EmployeeUserDetails(
                "EMP-HR-01",
                "hr@example.test",
                "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000",
                Role.HR,
                true
        );
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(claimsWithSubject("EMP-HR-01"));
        when(employeeUserDetailsService.loadUserByEmployeeId("EMP-HR-01")).thenReturn(hrUser);

        MockHttpServletRequest hrRequest = new MockHttpServletRequest("GET", "/api/hr/dashboard");
        hrRequest.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse hrResponse = new MockHttpServletResponse();
        FilterChain hrChain = mock(FilterChain.class);
        filter.doFilter(hrRequest, hrResponse, hrChain);

        Authentication hrAuth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(hrAuth).isNotNull();
        assertThat(hrAuth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_HR");
        verify(hrChain).doFilter(hrRequest, hrResponse);

        SecurityContextHolder.clearContext();
        EmployeeUserDetails disabledUser = new EmployeeUserDetails(
                "EMP-DIS-01",
                "disabled@example.test",
                "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000",
                Role.EMPLOYEE,
                false
        );
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(claimsWithSubject("EMP-DIS-01"));
        when(employeeUserDetailsService.loadUserByEmployeeId("EMP-DIS-01")).thenReturn(disabledUser);

        MockHttpServletRequest disabledRequest = new MockHttpServletRequest("GET", "/api/employees/profile");
        disabledRequest.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + SAMPLE_TOKEN);
        MockHttpServletResponse disabledResponse = new MockHttpServletResponse();
        FilterChain disabledChain = mock(FilterChain.class);
        filter.doFilter(disabledRequest, disabledResponse, disabledChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(disabledChain).doFilter(disabledRequest, disabledResponse);
    }
}
