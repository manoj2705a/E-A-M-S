package eams.backend.auth.controller;

import eams.backend.auth.dto.LoginRequest;
import eams.backend.auth.dto.LoginResponse;
import eams.backend.auth.dto.LogoutResponse;
import eams.backend.auth.dto.RegisterRequest;
import eams.backend.auth.dto.RegisterResponse;
import eams.backend.auth.service.AuthService;
import eams.backend.auth.service.RegistrationService;
import eams.backend.exception.DuplicateResourceException;
import eams.backend.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eams.backend.employee.entity.Role;

/**
 * Isolated MVC slice tests for {@link AuthController} and {@link GlobalExceptionHandler}.
 * Security filters are disabled ({@code addFilters = false}) to test controller mapping,
 * request validation, and exception responses in isolation without database or filter dependencies;
 * full SecurityFilterChain rules are covered separately by {@code SecurityConfigTest}.
 */
@WebMvcTest(controllers = AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AuthControllerTest {

    private static final String LOGIN_ENDPOINT = "/api/auth/login";
    private static final String REGISTER_ENDPOINT = "/api/auth/register";
    private static final String LOGOUT_ENDPOINT = "/api/auth/logout";
    private static final String SAMPLE_EMAIL = "sample.employee@example.test";
    private static final String SAMPLE_PASSWORD = "SampleSecret#2026";
    private static final String SAMPLE_TOKEN = "eyJhbGciOiJIUzI1NiJ9.samplePayload.sampleSignature";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private RegistrationService registrationService;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void shouldLoginSuccessfullyAndReturnSafeLoginResponse() throws Exception {
        LoginResponse expected = LoginResponse.success(
                SAMPLE_TOKEN,
                3600L,
                new LoginResponse.EmployeeSummary(
                        "EMP-TEST-001",
                        "Sample Employee",
                        SAMPLE_EMAIL,
                        "Engineering",
                        Role.EMPLOYEE
                )
        );
        when(authService.login(any(LoginRequest.class))).thenReturn(expected);

        String requestJson = jsonMapper.writeValueAsString(Map.of(
                "email", SAMPLE_EMAIL,
                "password", SAMPLE_PASSWORD
        ));

        MvcResult result = mockMvc.perform(post(LOGIN_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Login successful"))
                .andExpect(jsonPath("$.accessToken").value(SAMPLE_TOKEN))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.employee.employeeId").value("EMP-TEST-001"))
                .andExpect(jsonPath("$.employee.employeeName").value("Sample Employee"))
                .andExpect(jsonPath("$.employee.email").value(SAMPLE_EMAIL))
                .andExpect(jsonPath("$.employee.department").value("Engineering"))
                .andExpect(jsonPath("$.employee.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.employee.password").doesNotExist())
                .andExpect(jsonPath("$.employee.phoneNumber").doesNotExist())
                .andExpect(jsonPath("$.employee.id").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain(SAMPLE_PASSWORD);
        verify(authService).login(new LoginRequest(SAMPLE_EMAIL, SAMPLE_PASSWORD));
    }

    @Test
    void shouldReturnIdentical401JsonForWrongPasswordAndUnknownEmail() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new BadCredentialsException("Invalid email or password"));

        String wrongPasswordPayload = jsonMapper.writeValueAsString(Map.of(
                "email", SAMPLE_EMAIL,
                "password", "WrongPassword#2026"
        ));
        String unknownEmailPayload = jsonMapper.writeValueAsString(Map.of(
                "email", "missing.employee@example.test",
                "password", SAMPLE_PASSWORD
        ));

        String wrongPasswordBody = mockMvc.perform(post(LOGIN_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPasswordPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String unknownEmailBody = mockMvc.perform(post(LOGIN_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unknownEmailPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(wrongPasswordBody).isEqualTo(unknownEmailBody);
    }

    @Test
    void shouldReturn400WithFieldErrorsWhenEmailIsMissingBlankOrInvalid() throws Exception {
        String missingEmail = jsonMapper.writeValueAsString(Map.of("password", SAMPLE_PASSWORD));
        String blankEmail = jsonMapper.writeValueAsString(Map.of("email", "   ", "password", SAMPLE_PASSWORD));
        String invalidEmail = jsonMapper.writeValueAsString(Map.of("email", "not-an-email", "password", SAMPLE_PASSWORD));

        for (String payload : new String[]{missingEmail, blankEmail, invalidEmail}) {
            MvcResult result = mockMvc.perform(post(LOGIN_ENDPOINT)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.errors.email").isString())
                    .andReturn();

            assertThat(result.getResponse().getContentAsString()).doesNotContain(SAMPLE_PASSWORD);
        }

        verifyNoInteractions(authService);
    }

    @Test
    void shouldReturn400WithFieldErrorsWhenPasswordIsMissingOrBlank() throws Exception {
        String missingPassword = jsonMapper.writeValueAsString(Map.of("email", SAMPLE_EMAIL));
        String blankPassword = jsonMapper.writeValueAsString(Map.of("email", SAMPLE_EMAIL, "password", "   "));

        for (String payload : new String[]{missingPassword, blankPassword}) {
            mockMvc.perform(post(LOGIN_ENDPOINT)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.errors.password").isString());
        }

        verifyNoInteractions(authService);
    }

    @Test
    void shouldReturn400ForEmptyOrMalformedJsonBody() throws Exception {
        for (String payload : new String[]{"", "{invalid-json"}) {
            MvcResult result = mockMvc.perform(post(LOGIN_ENDPOINT)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Invalid request body"))
                    .andExpect(jsonPath("$.errors").doesNotExist())
                    .andReturn();

            String responseBody = result.getResponse().getContentAsString();
            assertThat(responseBody).doesNotContain("Jackson");
            assertThat(responseBody).doesNotContain("JsonParse");
        }

        verifyNoInteractions(authService);
    }

    @Test
    void shouldReturn500WithGenericMessageForUnexpectedException() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new RuntimeException("Simulated internal SQL connection detail"));

        String requestJson = jsonMapper.writeValueAsString(Map.of(
                "email", SAMPLE_EMAIL,
                "password", SAMPLE_PASSWORD
        ));

        MvcResult result = mockMvc.perform(post(LOGIN_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("Simulated internal SQL");
    }

    @Test
    void shouldRejectGetRequestsToLoginEndpoint() throws Exception {
        mockMvc.perform(get(LOGIN_ENDPOINT))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Method not allowed"));

        verifyNoInteractions(authService);
    }

    @Test
    void shouldRegisterEmployeeSuccessfullyAndReturn201Created() throws Exception {
        when(registrationService.register(any(RegisterRequest.class)))
                .thenReturn(RegisterResponse.registeredSuccessfully());

        String requestJson = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "Sample Employee",
                "employeeId", "EMP-REG-001",
                "email", SAMPLE_EMAIL,
                "phoneNumber", "+15550100200",
                "department", "Engineering",
                "password", SAMPLE_PASSWORD
        ));

        MvcResult result = mockMvc.perform(post(REGISTER_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Employee registered successfully"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain(SAMPLE_PASSWORD);
        verify(registrationService).register(new RegisterRequest(
                "Sample Employee",
                "EMP-REG-001",
                SAMPLE_EMAIL,
                "+15550100200",
                "Engineering",
                SAMPLE_PASSWORD
        ));
    }

    @Test
    void shouldIgnoreClientSuppliedRoleOnRegistration() throws Exception {
        when(registrationService.register(any(RegisterRequest.class)))
                .thenReturn(RegisterResponse.registeredSuccessfully());

        String payloadWithRole = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "Sample Employee",
                "employeeId", "EMP-REG-002",
                "email", SAMPLE_EMAIL,
                "phoneNumber", "+15550100201",
                "department", "HR",
                "password", SAMPLE_PASSWORD,
                "role", "HR"
        ));

        mockMvc.perform(post(REGISTER_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadWithRole))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        verify(registrationService).register(new RegisterRequest(
                "Sample Employee",
                "EMP-REG-002",
                SAMPLE_EMAIL,
                "+15550100201",
                "HR",
                SAMPLE_PASSWORD
        ));
    }

    @Test
    void shouldReturn400ValidationErrorsOnInvalidRegistrationPayloadWithoutExposingPassword() throws Exception {
        String invalidPayload = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "",
                "employeeId", " ",
                "email", "bad-email",
                "phoneNumber", "abc",
                "department", "",
                "password", "weak"
        ));

        MvcResult result = mockMvc.perform(post(REGISTER_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.employeeName").isString())
                .andExpect(jsonPath("$.errors.employeeId").isString())
                .andExpect(jsonPath("$.errors.email").isString())
                .andExpect(jsonPath("$.errors.phoneNumber").isString())
                .andExpect(jsonPath("$.errors.department").isString())
                .andExpect(jsonPath("$.errors.password").isString())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("weak");
        verifyNoInteractions(registrationService);
    }

    @Test
    void shouldReturn409ConflictForDuplicateResourceAndDataIntegrityViolation() throws Exception {
        when(registrationService.register(any(RegisterRequest.class)))
                .thenThrow(new DuplicateResourceException("Employee ID is already registered"))
                .thenThrow(new DuplicateResourceException("Email is already registered"))
                .thenThrow(new DataIntegrityViolationException("uk_employees_email SQL detail"));

        String validPayload = jsonMapper.writeValueAsString(Map.of(
                "employeeName", "Sample Employee",
                "employeeId", "EMP-REG-001",
                "email", SAMPLE_EMAIL,
                "phoneNumber", "+15550100200",
                "department", "Engineering",
                "password", SAMPLE_PASSWORD
        ));

        mockMvc.perform(post(REGISTER_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee ID is already registered"))
                .andExpect(jsonPath("$.errors").doesNotExist());

        mockMvc.perform(post(REGISTER_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Email is already registered"));

        MvcResult constraintResult = mockMvc.perform(post(REGISTER_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee ID or email is already registered"))
                .andReturn();

        assertThat(constraintResult.getResponse().getContentAsString()).doesNotContain("SQL detail");
    }

    @Test
    void shouldLogoutSuccessfullyAndReturn200Ok() throws Exception {
        String authHeader = "Bearer " + SAMPLE_TOKEN;
        when(authService.logout(authHeader)).thenReturn(LogoutResponse.loggedOut());

        MvcResult result = mockMvc.perform(post(LOGOUT_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Logout successful"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain(SAMPLE_TOKEN);
        verify(authService).logout(authHeader);
    }

    @Test
    void shouldReturn401WhenLogoutAuthorizationIsInvalidOrMissingInMvcSlice() throws Exception {
        when(authService.logout(null))
                .thenThrow(new BadCredentialsException("Invalid email or password"));

        mockMvc.perform(post(LOGOUT_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void shouldRejectGetRequestsToLogoutEndpoint() throws Exception {
        mockMvc.perform(get(LOGOUT_ENDPOINT))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Method not allowed"));

        verifyNoInteractions(authService);
    }
}
