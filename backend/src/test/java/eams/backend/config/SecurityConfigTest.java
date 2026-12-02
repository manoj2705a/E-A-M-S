package eams.backend.config;

import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.auth.security.JwtService;
import eams.backend.employee.entity.Employee;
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
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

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

    @Value("${app.jwt.secret}")
    private String testJwtSecret;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @AfterEach
    void cleanUpEmployees() {
        employeeRepository.deleteAll();
    }

    private void saveSampleEmployee() {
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
    }
}
