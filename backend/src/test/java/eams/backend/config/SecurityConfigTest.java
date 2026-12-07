package eams.backend.config;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.repository.AttendancePunchRepository;
import eams.backend.auth.entity.RevokedToken;
import eams.backend.auth.repository.RevokedTokenRepository;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.auth.security.JwtService;
import eams.backend.auth.security.TokenRevocationService;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(SecurityConfigTest.TestProtectedEndpointConfig.class)
class SecurityConfigTest {

    private static final String SAMPLE_EMPLOYEE_ID = "EMP-SEC-001";
    private static final String SAMPLE_EMAIL = "sample.sec@example.test";
    private static final String SAMPLE_RAW_PASSWORD = "SamplePassword#2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private RevokedTokenRepository revokedTokenRepository;

    @Autowired
    private TokenRevocationService tokenRevocationService;

    @Autowired
    private AttendancePunchRepository attendancePunchRepository;

    @Autowired
    private Clock attendanceClock;

    @Value("${app.jwt.secret}")
    private String testJwtSecret;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @AfterEach
    void cleanUpTestData() {
        attendancePunchRepository.deleteAll();
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();
    }

    private void saveSampleEmployee() {
        attendancePunchRepository.deleteAll();
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();
        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId(SAMPLE_EMPLOYEE_ID)
                .employeeName("Sample Security User")
                .email(SAMPLE_EMAIL)
                .phoneNumber("+15550100088")
                .department("IT")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .build());
    }

    @Test
    void shouldExposeBCryptPasswordEncoderAndAuthenticationManager() {
        assertThat(authenticationManager).isNotNull();
        assertThat(passwordEncoder).isInstanceOf(BCryptPasswordEncoder.class);

        String rawPassword = "SamplePassword#2026";
        String encoded = passwordEncoder.encode(rawPassword);

        assertThat(encoded).isNotBlank();
        assertThat(encoded).isNotEqualTo(rawPassword);
        assertThat(encoded).startsWith("$2");
        assertThat(passwordEncoder.matches(rawPassword, encoded)).isTrue();
        assertThat(passwordEncoder.matches("DifferentPassword#2026", encoded)).isFalse();
    }

    @Test
    void shouldRejectWildcardOrBlankCorsOrigins() {
        assertThatThrownBy(() -> new SecurityConfig("*"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecurityConfig("http://localhost:3000, https://*"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecurityConfig("   "))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldReturn401JsonForUnauthenticatedProtectedEndpoints() throws Exception {
        mockMvc.perform(get("/api/employees/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));
    }

    @Test
    void shouldPermitOnlyExactPublicAuthPostRoutesThroughSecurity() throws Exception {
        mockMvc.perform(post("/api/auth/register"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));

        mockMvc.perform(post("/api/auth/login"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));

        mockMvc.perform(get("/api/auth/register"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/login"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldKeepUnknownRoutesProtected() throws Exception {
        mockMvc.perform(get("/api/unknown"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(post("/api/unknown"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldAllowConfiguredCorsOriginAndRejectUntrustedOrigin() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void shouldRejectUnauthenticatedInvalidAndExpiredJwtOnProtectedTestEndpoint() throws Exception {
        saveSampleEmployee();
        SecretKey signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(testJwtSecret));
        Instant past = Instant.now().minus(2, ChronoUnit.HOURS);
        String expiredToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(SAMPLE_EMPLOYEE_ID)
                .issuedAt(Date.from(past.minus(1, ChronoUnit.HOURS)))
                .expiration(Date.from(past))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        mockMvc.perform(get("/api/test/protected"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(get("/api/test/protected")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(get("/api/test/protected")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));
    }

    @Test
    void shouldAuthenticateValidJwtAndExposeEmployeePrincipalOnProtectedTestEndpoint() throws Exception {
        saveSampleEmployee();
        String validToken = jwtService.generateToken(SAMPLE_EMPLOYEE_ID);

        mockMvc.perform(get("/api/test/protected")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employeeId").value(SAMPLE_EMPLOYEE_ID));
    }

    @Test
    void shouldAllowPostLoginEvenWhenStaleBearerHeaderIsPresent() throws Exception {
        saveSampleEmployee();
        String loginPayload = jsonMapper.writeValueAsString(Map.of(
                "email", SAMPLE_EMAIL,
                "password", SAMPLE_RAW_PASSWORD
        ));

        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer stale.expired.or.invalid.token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.employee.employeeId").value(SAMPLE_EMPLOYEE_ID));
    }

    @Test
    void shouldRegisterNewEmployeeWithStaleBearerHeaderEnforceDuplicatesAndAllowLogin() throws Exception {
        String registerPayload = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "  New Sample User  ",
                "employeeId", "EMP-REG-900",
                "email", "  New.Sample@Example.Test ",
                "phoneNumber", "+15550100900",
                "department", "HR",
                "password", SAMPLE_RAW_PASSWORD
        ));

        mockMvc.perform(post("/api/auth/register")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer stale.expired.or.invalid.token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Employee registered successfully"));

        String duplicateIdPayload = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "Another User",
                "employeeId", "EMP-REG-900",
                "email", "other.sample@example.test",
                "phoneNumber", "+15550100901",
                "department", "Finance",
                "password", SAMPLE_RAW_PASSWORD
        ));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateIdPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee ID is already registered"));

        String duplicateEmailPayload = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "Another User",
                "employeeId", "EMP-REG-901",
                "email", "NEW.SAMPLE@EXAMPLE.TEST",
                "phoneNumber", "+15550100902",
                "department", "Finance",
                "password", SAMPLE_RAW_PASSWORD
        ));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateEmailPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Email is already registered"));

        String loginPayload = jsonMapper.writeValueAsString(Map.of(
                "email", "new.sample@example.test",
                "password", SAMPLE_RAW_PASSWORD
        ));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.employee.employeeId").value("EMP-REG-900"))
                .andExpect(jsonPath("$.employee.email").value("new.sample@example.test"));
    }

    @Test
    void shouldRejectInvalidAndExpiredTokensOnLogoutAndEnforceRevocationReplayAndFreshLogin() throws Exception {
        saveSampleEmployee();

        SecretKey signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(testJwtSecret));
        Instant past = Instant.now().minus(2, ChronoUnit.HOURS);
        String expiredToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(SAMPLE_EMPLOYEE_ID)
                .issuedAt(Date.from(past.minus(1, ChronoUnit.HOURS)))
                .expiration(Date.from(past))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        for (String badAuthHeader : new String[]{
                "Bearer invalid.jwt.token",
                "Bearer " + expiredToken,
                "Basic dXNlcjpwYXNz",
                "Bearer   "
        }) {
            mockMvc.perform(post("/api/auth/logout")
                            .header(HttpHeaders.AUTHORIZATION, badAuthHeader))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Unauthorized"));
        }

        String loginPayload = jsonMapper.writeValueAsString(Map.of(
                "email", SAMPLE_EMAIL,
                "password", SAMPLE_RAW_PASSWORD
        ));
        String loginResponseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String firstToken = jsonMapper.readTree(loginResponseBody).get("accessToken").asString();

        mockMvc.perform(get("/api/test/protected")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(SAMPLE_EMPLOYEE_ID));

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Logout successful"));

        List<RevokedToken> persisted = revokedTokenRepository.findAll();
        assertThat(persisted).hasSize(1);
        assertThat(persisted.get(0).getTokenHash()).hasSize(64);
        assertThat(persisted.get(0).getTokenHash()).doesNotContain(firstToken);
        assertThat(persisted.get(0).getExpiresAt()).isAfter(Instant.now());

        mockMvc.perform(get("/api/test/protected")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        String secondLoginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String secondToken = jsonMapper.readTree(secondLoginBody).get("accessToken").asString();

        assertThat(secondToken).isNotEqualTo(firstToken);
        mockMvc.perform(get("/api/test/protected")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(SAMPLE_EMPLOYEE_ID));
    }

    @Test
    void shouldHandleConcurrentDuplicateRevocationSafelyAgainstH2() throws Exception {
        String token = jwtService.generateToken(SAMPLE_EMPLOYEE_ID);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> {
                ready.countDown();
                start.await();
                tokenRevocationService.revokeToken(token);
                return null;
            });
            Future<?> second = executor.submit(() -> {
                ready.countDown();
                start.await();
                tokenRevocationService.revokeToken(token);
                return null;
            });

            ready.await();
            start.countDown();
            first.get();
            second.get();
        } finally {
            executor.shutdown();
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        }

        assertThat(revokedTokenRepository.findAll()).hasSize(1);
        assertThat(tokenRevocationService.isTokenRevoked(token)).isTrue();
    }

    @Test
    void shouldEnforceJwtAuthDataIsolationAndRevocationOnEmployeeProfileEndpoint() throws Exception {
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();

        Employee employeeA = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-A")
                .employeeName("Employee Alpha")
                .email("alpha@example.test")
                .phoneNumber("9876543210")
                .department("IT")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .build());

        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-B")
                .employeeName("Employee Beta")
                .email("beta@example.test")
                .phoneNumber("9123456789")
                .department("HR")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .build());

        SecretKey signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(testJwtSecret));
        Instant past = Instant.now().minus(2, ChronoUnit.HOURS);
        String expiredToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(employeeA.getEmployeeId())
                .issuedAt(Date.from(past.minus(1, ChronoUnit.HOURS)))
                .expiration(Date.from(past))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        mockMvc.perform(get("/api/employees/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(get("/api/employees/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(get("/api/employees/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        String loginPayloadA = jsonMapper.writeValueAsString(Map.of(
                "email", "alpha@example.test",
                "password", SAMPLE_RAW_PASSWORD
        ));
        String loginResponseBodyA = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayloadA))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String tokenA = jsonMapper.readTree(loginResponseBodyA).get("accessToken").asString();

        String profileResponse = mockMvc.perform(get("/api/employees/profile")
                        .queryParam("employeeId", "EMP-B")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Employee profile fetched successfully"))
                .andExpect(jsonPath("$.employee.employeeId").value("EMP-A"))
                .andExpect(jsonPath("$.employee.employeeName").value("Employee Alpha"))
                .andExpect(jsonPath("$.employee.email").value("alpha@example.test"))
                .andExpect(jsonPath("$.employee.phoneNumber").value("9876543210"))
                .andExpect(jsonPath("$.employee.department").value("IT"))
                .andExpect(jsonPath("$.employee.password").doesNotExist())
                .andExpect(jsonPath("$.employee.id").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(profileResponse).doesNotContain("EMP-B", "Employee Beta", "beta@example.test", "9123456789");
        assertThat(profileResponse).doesNotContain(SAMPLE_RAW_PASSWORD);

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/employees/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));
    }

    @Test
    void shouldEnforceRoleBasedAuthorizationForEmployeeAndHrAcrossRouteAndMethodSecurity() throws Exception {
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();

        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-ROLE-01")
                .employeeName("Regular Employee")
                .email("emp.role@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("HR-ROLE-01")
                .employeeName("HR Manager")
                .email("hr.role@example.test")
                .phoneNumber("9876543211")
                .department("HR")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.HR)
                .enabled(true)
                .build());

        String empLoginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "email", "emp.role@example.test",
                                "password", SAMPLE_RAW_PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.role").value("EMPLOYEE"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String empToken = jsonMapper.readTree(empLoginBody).get("accessToken").asString();

        String hrLoginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "email", "hr.role@example.test",
                                "password", SAMPLE_RAW_PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.role").value("HR"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String hrToken = jsonMapper.readTree(hrLoginBody).get("accessToken").asString();

        // Employee can access own employee-authorized endpoints
        mockMvc.perform(get("/api/employees/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.role").value("EMPLOYEE"));

        mockMvc.perform(get("/api/attendance/punches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk());

        // Employee is blocked from HR route-level and @PreAuthorize method-level endpoints
        mockMvc.perform(get("/api/hr/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        mockMvc.perform(get("/api/test/method-hr")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        // HR can access HR-authorized endpoints and own profile/attendance
        mockMvc.perform(get("/api/hr/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employeeId").value("HR-ROLE-01"));

        mockMvc.perform(get("/api/test/method-hr")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employeeId").value("HR-ROLE-01"));

        mockMvc.perform(get("/api/employees/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.role").value("HR"));

        mockMvc.perform(get("/api/attendance/punches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk());
    }

    @Test
    void shouldForceEmployeeRoleOnPublicRegistrationEvenWhenClientSuppliesHrRole() throws Exception {
        String registerPayload = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "Attempted Escalation",
                "employeeId", "EMP-ESC-001",
                "email", "escalate@example.test",
                "phoneNumber", "+15550100911",
                "department", "HR",
                "password", SAMPLE_RAW_PASSWORD,
                "role", "HR"
        ));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        Employee persisted = employeeRepository.findByEmployeeId("EMP-ESC-001").orElseThrow();
        assertThat(persisted.getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(persisted.isEnabled()).isTrue();

        String loginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "email", "escalate@example.test",
                                "password", SAMPLE_RAW_PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.role").value("EMPLOYEE"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = jsonMapper.readTree(loginBody).get("accessToken").asString();

        mockMvc.perform(get("/api/hr/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void shouldRejectDisabledEmployeeOnLoginAndBlockExistingJwt() throws Exception {
        saveSampleEmployee();

        String loginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "email", SAMPLE_EMAIL,
                                "password", SAMPLE_RAW_PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String activeToken = jsonMapper.readTree(loginBody).get("accessToken").asString();

        mockMvc.perform(get("/api/employees/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken))
                .andExpect(status().isOk());

        Employee employee = employeeRepository.findByEmployeeId(SAMPLE_EMPLOYEE_ID).orElseThrow();
        employee.setEnabled(false);
        employeeRepository.saveAndFlush(employee);

        // Existing JWT is immediately rejected when account is disabled in database
        mockMvc.perform(get("/api/employees/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        // Fresh login is also rejected
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "email", SAMPLE_EMAIL,
                                "password", SAMPLE_RAW_PASSWORD
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void shouldAllowPutPatchDeleteCorsPreflightAndReturn404ForUnknownEndpointWhenAuthenticated() throws Exception {
        saveSampleEmployee();
        String token = jwtService.generateToken(SAMPLE_EMPLOYEE_ID);

        for (String method : new String[]{"PUT", "PATCH", "DELETE"}) {
            mockMvc.perform(options("/api/employees/profile")
                            .header("Origin", "http://localhost:3000")
                            .header("Access-Control-Request-Method", method)
                            .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        }

        mockMvc.perform(get("/api/does-not-exist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Resource not found"));
    }

    @Test
    void shouldEnforceSecurityAndReturnAccurateStatisticsOnHrDashboardEndpoint() throws Exception {
        attendancePunchRepository.deleteAll();
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();

        // 1. Unauthenticated request receives 401
        mockMvc.perform(get("/api/hr/dashboard"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        Employee regularEmployee = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-DASH-01")
                .employeeName("Dashboard Employee")
                .email("emp.dash@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        Employee hrManager = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("HR-DASH-01")
                .employeeName("Dashboard HR")
                .email("hr.dash@example.test")
                .phoneNumber("9876543211")
                .department("HR")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.HR)
                .enabled(true)
                .build());

        employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-DASH-02")
                .employeeName("Disabled Employee")
                .email("disabled.dash@example.test")
                .phoneNumber("9876543212")
                .department("Finance")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(false)
                .build());

        String empToken = jwtService.generateToken(regularEmployee.getEmployeeId());
        String hrToken = jwtService.generateToken(hrManager.getEmployeeId());

        // 2. Employee receives 403 Forbidden
        mockMvc.perform(get("/api/hr/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        // 3. HR succeeds with empty attendance records
        LocalDate todayIst = LocalDate.now(attendanceClock);
        mockMvc.perform(get("/api/hr/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dashboard.attendanceDate").value(todayIst.toString()))
                .andExpect(jsonPath("$.dashboard.employees.totalEmployees").value(3))
                .andExpect(jsonPath("$.dashboard.employees.enabledEmployees").value(2))
                .andExpect(jsonPath("$.dashboard.employees.disabledEmployees").value(1))
                .andExpect(jsonPath("$.dashboard.todayAttendance.presentToday").value(0))
                .andExpect(jsonPath("$.dashboard.todayAttendance.totalPunchesToday").value(0))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.MORNING").value(0))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByTimingStatus.ON_TIME").value(0));

        // 4. Populate today's punches + yesterday's punch and verify aggregated dashboard counts
        Instant now = attendanceClock.instant();
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                regularEmployee, todayIst, PunchType.MORNING, now,
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.ON_TIME, 0,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", now));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                regularEmployee, todayIst, PunchType.LUNCH, now,
                PunchType.LUNCH.getScheduledTime(), PunchTimingStatus.LATE, 4,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", now));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                hrManager, todayIst, PunchType.MORNING, now,
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.EARLY, 3,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", now));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                hrManager, todayIst.minusDays(1), PunchType.MORNING, now.minus(1, ChronoUnit.DAYS),
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.ON_TIME, 0,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", now.minus(1, ChronoUnit.DAYS)));

        mockMvc.perform(get("/api/hr/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dashboard.employees.totalEmployees").value(3))
                .andExpect(jsonPath("$.dashboard.employees.enabledEmployees").value(2))
                .andExpect(jsonPath("$.dashboard.employees.disabledEmployees").value(1))
                .andExpect(jsonPath("$.dashboard.todayAttendance.presentToday").value(2))
                .andExpect(jsonPath("$.dashboard.todayAttendance.totalPunchesToday").value(3))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.MORNING").value(2))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.LUNCH").value(1))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.LUNCH_END").value(0))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.EVENING").value(0))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByTimingStatus.EARLY").value(1))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByTimingStatus.ON_TIME").value(1))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByTimingStatus.LATE").value(1));
    }

    @Test
    void shouldEnforceSecurityAndSupportSearchPaginationAndDetailsOnHrEmployeesEndpoints() throws Exception {
        attendancePunchRepository.deleteAll();
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();

        // 1. Unauthenticated requests receive 401
        mockMvc.perform(get("/api/hr/employees"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        mockMvc.perform(get("/api/hr/employees/EMP-ANY"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        Employee alice = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-HRV-01")
                .employeeName("Alice Alpha")
                .email("alice.hrv@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        Employee bob = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-HRV-02")
                .employeeName("Bob Beta")
                .email("bob.hrv@example.test")
                .phoneNumber("9876543211")
                .department("Finance")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(false)
                .build());

        Employee hrAdmin = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("HR-HRV-03")
                .employeeName("Carol HR")
                .email("carol.hrv@example.test")
                .phoneNumber("9876543212")
                .department("HR")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.HR)
                .enabled(true)
                .build());

        String empToken = jwtService.generateToken(alice.getEmployeeId());
        String hrToken = jwtService.generateToken(hrAdmin.getEmployeeId());

        // 2. ROLE_EMPLOYEE receives 403 Forbidden
        mockMvc.perform(get("/api/hr/employees")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        mockMvc.perform(get("/api/hr/employees/" + bob.getEmployeeId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        // 3. HR retrieves paginated employee list without sensitive data
        String listJson = mockMvc.perform(get("/api/hr/employees")
                        .queryParam("page", "0")
                        .queryParam("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employees.length()").value(2))
                .andExpect(jsonPath("$.employees[0].employeeId").value("EMP-HRV-01"))
                .andExpect(jsonPath("$.employees[1].employeeId").value("EMP-HRV-02"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.employees[0].password").doesNotExist())
                .andExpect(jsonPath("$.employees[0].id").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(listJson).doesNotContain(SAMPLE_RAW_PASSWORD, alice.getPassword());

        // 4. HR filters/searches and gets empty list cleanly
        mockMvc.perform(get("/api/hr/employees")
                        .queryParam("search", "bob")
                        .queryParam("enabled", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees.length()").value(1))
                .andExpect(jsonPath("$.employees[0].employeeId").value("EMP-HRV-02"))
                .andExpect(jsonPath("$.employees[0].enabled").value(false));

        mockMvc.perform(get("/api/hr/employees")
                        .queryParam("search", "no-such-person")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));

        // 5. HR retrieves single employee details and receives 404 for unknown employeeId
        String singleJson = mockMvc.perform(get("/api/hr/employees/" + bob.getEmployeeId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employee.employeeId").value("EMP-HRV-02"))
                .andExpect(jsonPath("$.employee.employeeName").value("Bob Beta"))
                .andExpect(jsonPath("$.employee.email").value("bob.hrv@example.test"))
                .andExpect(jsonPath("$.employee.phoneNumber").value("9876543211"))
                .andExpect(jsonPath("$.employee.department").value("Finance"))
                .andExpect(jsonPath("$.employee.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.employee.enabled").value(false))
                .andExpect(jsonPath("$.employee.password").doesNotExist())
                .andExpect(jsonPath("$.employee.id").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(singleJson).doesNotContain(SAMPLE_RAW_PASSWORD, bob.getPassword());

        mockMvc.perform(get("/api/hr/employees/EMP-UNKNOWN-999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee not found"));
    }

    @Test
    void shouldEnforceSecurityFilteringAndChronologicalOrderOnHrEmployeeAttendanceEndpoint() throws Exception {
        attendancePunchRepository.deleteAll();
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();

        // 1. Unauthenticated receives 401
        mockMvc.perform(get("/api/hr/employees/EMP-ANY/attendance"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        Employee targetEmployee = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-ATTV-01")
                .employeeName("Attendance Target")
                .email("attv.target@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        Employee noAttendanceEmployee = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-ATTV-02")
                .employeeName("No Punches Yet")
                .email("attv.empty@example.test")
                .phoneNumber("9876543211")
                .department("Finance")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        Employee hrAdmin = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("HR-ATTV-03")
                .employeeName("HR Reviewer")
                .email("attv.hr@example.test")
                .phoneNumber("9876543212")
                .department("HR")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.HR)
                .enabled(true)
                .build());

        String empToken = jwtService.generateToken(targetEmployee.getEmployeeId());
        String hrToken = jwtService.generateToken(hrAdmin.getEmployeeId());

        // 2. ROLE_EMPLOYEE receives 403 Forbidden
        mockMvc.perform(get("/api/hr/employees/" + targetEmployee.getEmployeeId() + "/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        // 3. Unknown employee returns 404
        mockMvc.perform(get("/api/hr/employees/EMP-MISSING-404/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee not found"));

        // 4. Employee with no attendance receives valid empty response
        mockMvc.perform(get("/api/hr/employees/" + noAttendanceEmployee.getEmployeeId() + "/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employeeId").value("EMP-ATTV-02"))
                .andExpect(jsonPath("$.totalRecords").value(0))
                .andExpect(jsonPath("$.records.length()").value(0));

        // Save punches out of chronological order and across dates
        LocalDate day1 = LocalDate.of(2026, 12, 1);
        LocalDate day2 = LocalDate.of(2026, 12, 3);
        LocalDate day3 = LocalDate.of(2026, 12, 5);

        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                targetEmployee, day2, PunchType.EVENING, Instant.parse("2026-12-03T13:35:00Z"),
                PunchType.EVENING.getScheduledTime(), PunchTimingStatus.LATE, 5,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-03T13:35:00Z")));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                targetEmployee, day1, PunchType.MORNING, Instant.parse("2026-12-01T04:28:00Z"),
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.EARLY, 2,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-01T04:28:00Z")));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                targetEmployee, day2, PunchType.MORNING, Instant.parse("2026-12-03T04:32:00Z"),
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.ON_TIME, 0,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-03T04:32:00Z")));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                targetEmployee, day3, PunchType.MORNING, Instant.parse("2026-12-05T04:30:00Z"),
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.ON_TIME, 0,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-05T04:30:00Z")));

        // 5. Date-range filtering returns records in chronological order
        mockMvc.perform(get("/api/hr/employees/" + targetEmployee.getEmployeeId() + "/attendance")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-03")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(3))
                .andExpect(jsonPath("$.records[0].attendanceDate").value("2026-12-01"))
                .andExpect(jsonPath("$.records[0].punchType").value("MORNING"))
                .andExpect(jsonPath("$.records[0].timingStatus").value("EARLY"))
                .andExpect(jsonPath("$.records[1].attendanceDate").value("2026-12-03"))
                .andExpect(jsonPath("$.records[1].punchType").value("MORNING"))
                .andExpect(jsonPath("$.records[1].timingStatus").value("ON_TIME"))
                .andExpect(jsonPath("$.records[2].attendanceDate").value("2026-12-03"))
                .andExpect(jsonPath("$.records[2].punchType").value("EVENING"))
                .andExpect(jsonPath("$.records[2].timingStatus").value("LATE"));

        // 6. PunchType filtering works accurately
        mockMvc.perform(get("/api/hr/employees/" + targetEmployee.getEmployeeId() + "/attendance")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-05")
                        .queryParam("punchType", "MORNING")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(3))
                .andExpect(jsonPath("$.records[0].attendanceDate").value("2026-12-01"))
                .andExpect(jsonPath("$.records[1].attendanceDate").value("2026-12-03"))
                .andExpect(jsonPath("$.records[2].attendanceDate").value("2026-12-05"));

        // 7. Invalid date range and invalid punchType return 400
        mockMvc.perform(get("/api/hr/employees/" + targetEmployee.getEmployeeId() + "/attendance")
                        .queryParam("fromDate", "2026-12-10")
                        .queryParam("toDate", "2026-12-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/hr/employees/" + targetEmployee.getEmployeeId() + "/attendance")
                        .queryParam("punchType", "MIDNIGHT")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        // 8. 365-day cap enforced identically on both Employee history and HR history endpoints
        mockMvc.perform(get("/api/attendance/punches")
                        .queryParam("startDate", "2026-01-01")
                        .queryParam("endDate", "2026-12-31")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        mockMvc.perform(get("/api/attendance/punches")
                        .queryParam("startDate", "2026-01-01")
                        .queryParam("endDate", "2027-01-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Attendance history date range cannot exceed 365 days."));

        mockMvc.perform(get("/api/hr/employees/" + targetEmployee.getEmployeeId() + "/attendance")
                        .queryParam("fromDate", "2026-01-01")
                        .queryParam("toDate", "2026-12-31")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(4));

        mockMvc.perform(get("/api/hr/employees/" + targetEmployee.getEmployeeId() + "/attendance")
                        .queryParam("fromDate", "2026-01-01")
                        .queryParam("toDate", "2027-01-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Attendance history date range cannot exceed 365 days."));
    }

    @Test
    void shouldEnforceSecurityFilteringPaginationAndSummaryOnHrAttendanceReportsEndpoint() throws Exception {
        attendancePunchRepository.deleteAll();
        revokedTokenRepository.deleteAll();
        employeeRepository.deleteAll();

        // 1. Unauthenticated receives 401
        mockMvc.perform(get("/api/hr/attendance/reports"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        Employee engEmployee = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-RPT-A")
                .employeeName("Alice Engineer")
                .email("rpt.a@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        Employee finEmployee = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-RPT-B")
                .employeeName("Bob Finance")
                .email("rpt.b@example.test")
                .phoneNumber("9876543211")
                .department("Finance")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        Employee hrUser = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("HR-RPT-C")
                .employeeName("Carol HR")
                .email("rpt.c@example.test")
                .phoneNumber("9876543212")
                .department("HR")
                .password(passwordEncoder.encode(SAMPLE_RAW_PASSWORD))
                .role(Role.HR)
                .enabled(true)
                .build());

        String empToken = jwtService.generateToken(engEmployee.getEmployeeId());
        String hrToken = jwtService.generateToken(hrUser.getEmployeeId());

        // 2. ROLE_EMPLOYEE receives 403 Forbidden
        mockMvc.perform(get("/api/hr/attendance/reports")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        // 3. Empty report returns valid empty structure with zero counts
        mockMvc.perform(get("/api/hr/attendance/reports")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(0))
                .andExpect(jsonPath("$.summary.distinctEmployeesWithAttendance").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.records.length()").value(0));

        // Seed punches across employees, departments, dates, punch types, and timing statuses
        LocalDate d1 = LocalDate.of(2026, 12, 1);
        LocalDate d2 = LocalDate.of(2026, 12, 2);
        LocalDate d3 = LocalDate.of(2026, 12, 5);

        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                engEmployee, d2, PunchType.EVENING, Instant.parse("2026-12-02T13:35:00Z"),
                PunchType.EVENING.getScheduledTime(), PunchTimingStatus.LATE, 5,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-02T13:35:00Z")));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                finEmployee, d1, PunchType.MORNING, Instant.parse("2026-12-01T04:32:00Z"),
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.ON_TIME, 0,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-01T04:32:00Z")));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                engEmployee, d1, PunchType.MORNING, Instant.parse("2026-12-01T04:28:00Z"),
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.EARLY, 2,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-01T04:28:00Z")));
        attendancePunchRepository.saveAndFlush(new AttendancePunch(
                finEmployee, d3, PunchType.LUNCH, Instant.parse("2026-12-05T08:00:00Z"),
                PunchType.LUNCH.getScheduledTime(), PunchTimingStatus.ON_TIME, 0,
                12.9716, 77.5946, UUID.randomUUID() + ".png", "image/png", Instant.parse("2026-12-05T08:00:00Z")));

        // 4. Paginated report across d1..d2 preserves full summary across all 3 matching punches and chronological order
        String reportJson = mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-02")
                        .queryParam("page", "0")
                        .queryParam("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(3))
                .andExpect(jsonPath("$.summary.distinctEmployeesWithAttendance").value(2))
                .andExpect(jsonPath("$.summary.punchesByType.MORNING").value(2))
                .andExpect(jsonPath("$.summary.punchesByType.EVENING").value(1))
                .andExpect(jsonPath("$.summary.punchesByTimingStatus.EARLY").value(1))
                .andExpect(jsonPath("$.summary.punchesByTimingStatus.ON_TIME").value(1))
                .andExpect(jsonPath("$.summary.punchesByTimingStatus.LATE").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.hasPrevious").value(false))
                .andExpect(jsonPath("$.records.length()").value(2))
                .andExpect(jsonPath("$.records[0].employeeId").value("EMP-RPT-A"))
                .andExpect(jsonPath("$.records[1].employeeId").value("EMP-RPT-B"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(reportJson).doesNotContain(SAMPLE_RAW_PASSWORD, engEmployee.getPassword(), "12.9716", "77.5946", ".png");

        // 4b. Middle page (size=1 across 3 matching punches in d1..d2), last page, and out-of-range page
        mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-02")
                        .queryParam("page", "1")
                        .queryParam("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.hasPrevious").value(true))
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(3))
                .andExpect(jsonPath("$.records.length()").value(1))
                .andExpect(jsonPath("$.records[0].employeeId").value("EMP-RPT-B"));

        mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-02")
                        .queryParam("page", "1")
                        .queryParam("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.hasPrevious").value(true))
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(3))
                .andExpect(jsonPath("$.records.length()").value(1))
                .andExpect(jsonPath("$.records[0].employeeId").value("EMP-RPT-A"));

        mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-02")
                        .queryParam("page", "4")
                        .queryParam("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(4))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.hasPrevious").value(true))
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(3))
                .andExpect(jsonPath("$.records.length()").value(0));

        // 5. Filter by department, employeeId, punchType, timingStatus
        mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-05")
                        .queryParam("department", "engineering")
                        .queryParam("punchType", "EVENING")
                        .queryParam("timingStatus", "LATE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(1))
                .andExpect(jsonPath("$.summary.distinctEmployeesWithAttendance").value(1))
                .andExpect(jsonPath("$.records[0].employeeId").value("EMP-RPT-A"))
                .andExpect(jsonPath("$.records[0].punchType").value("EVENING"))
                .andExpect(jsonPath("$.records[0].timingStatus").value("LATE"));

        mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-05")
                        .queryParam("employeeId", "EMP-RPT-B")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(2))
                .andExpect(jsonPath("$.summary.distinctEmployeesWithAttendance").value(1));

        // 6. Invalid date range and invalid enum return 400
        mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("fromDate", "2026-12-10")
                        .queryParam("toDate", "2026-12-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/hr/attendance/reports")
                        .queryParam("timingStatus", "ABSENT")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));
    }

    @TestConfiguration
    static class TestProtectedEndpointConfig {

        @Bean
        TestProtectedController testProtectedController() {
            return new TestProtectedController();
        }
    }

    @RestController
    static class TestProtectedController {

        @GetMapping("/api/test/protected")
        public Map<String, Object> protectedEndpoint(@AuthenticationPrincipal EmployeeUserDetails principal) {
            return Map.of(
                    "success", true,
                    "employeeId", principal.getEmployeeId()
            );
        }

        @GetMapping("/api/hr/test")
        public Map<String, Object> hrRouteEndpoint(@AuthenticationPrincipal EmployeeUserDetails principal) {
            return Map.of(
                    "success", true,
                    "employeeId", principal.getEmployeeId()
            );
        }

        @GetMapping("/api/test/method-hr")
        @PreAuthorize("hasRole('HR')")
        public Map<String, Object> hrMethodEndpoint(@AuthenticationPrincipal EmployeeUserDetails principal) {
            return Map.of(
                    "success", true,
                    "employeeId", principal.getEmployeeId()
            );
        }
    }
}
