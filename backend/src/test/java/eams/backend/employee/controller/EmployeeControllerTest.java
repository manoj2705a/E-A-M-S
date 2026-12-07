package eams.backend.employee.controller;

import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.service.EmployeeService;
import eams.backend.exception.GlobalExceptionHandler;
import eams.backend.exception.ResourceNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Isolated MVC slice tests for {@link EmployeeController} and {@link GlobalExceptionHandler}.
 * Security filters are disabled ({@code addFilters = false}); full SecurityFilterChain
 * authentication and isolation are verified in {@code SecurityConfigTest}.
 */
@WebMvcTest(controllers = EmployeeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class EmployeeControllerTest {

    private static final String PROFILE_ENDPOINT = "/api/employees/profile";
    private static final String SAMPLE_EMPLOYEE_ID = "EMP-001";
    private static final String SAMPLE_EMAIL = "sample.profile@example.test";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmployeeService employeeService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String employeeId, String email) {
    EmployeeUserDetails principal = new EmployeeUserDetails(
            employeeId,
            email,
            "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000",
            Role.EMPLOYEE
    );
    principal.eraseCredentials();
    SecurityContextHolder.getContext().setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                    principal, null, principal.getAuthorities())
    );
  }

    @Test
    void shouldReturnAuthenticatedEmployeeProfileAndIgnoreQueryParamSpoofing() throws Exception {
        authenticateAs(SAMPLE_EMPLOYEE_ID, SAMPLE_EMAIL);

        EmployeeResponse expected = new EmployeeResponse(
                true,
                "Employee profile fetched successfully",
                new EmployeeResponse.EmployeeProfile(
                        SAMPLE_EMPLOYEE_ID,
                        "Sample Employee",
                        SAMPLE_EMAIL,
                        "9876543210",
                        "IT"
                )
        );
        when(employeeService.getProfile(SAMPLE_EMPLOYEE_ID)).thenReturn(expected);

        MvcResult result = mockMvc.perform(get(PROFILE_ENDPOINT).queryParam("employeeId", "EMP-B"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Employee profile fetched successfully"))
                .andExpect(jsonPath("$.employee.employeeId").value(SAMPLE_EMPLOYEE_ID))
                .andExpect(jsonPath("$.employee.employeeName").value("Sample Employee"))
                .andExpect(jsonPath("$.employee.email").value(SAMPLE_EMAIL))
                .andExpect(jsonPath("$.employee.phoneNumber").value("9876543210"))
                .andExpect(jsonPath("$.employee.department").value("IT"))
                .andExpect(jsonPath("$.employee.password").doesNotExist())
                .andExpect(jsonPath("$.employee.id").doesNotExist())
                .andExpect(jsonPath("$.employee.createdAt").doesNotExist())
                .andExpect(jsonPath("$.employee.updatedAt").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("EMP-B");
        verify(employeeService).getProfile(SAMPLE_EMPLOYEE_ID);
    }

    @Test
    void shouldReturn404WhenAuthenticatedProfileIsMissing() throws Exception {
        authenticateAs(SAMPLE_EMPLOYEE_ID, SAMPLE_EMAIL);
        when(employeeService.getProfile(SAMPLE_EMPLOYEE_ID))
                .thenThrow(new ResourceNotFoundException("Employee profile not found"));

        mockMvc.perform(get(PROFILE_ENDPOINT))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee profile not found"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void shouldFailClosedWith401WhenPrincipalIsMissing() throws Exception {
        mockMvc.perform(get(PROFILE_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(employeeService);
    }

    @Test
    void shouldReturn405WhenPostingToProfileEndpointInMvcSlice() throws Exception {
        authenticateAs(SAMPLE_EMPLOYEE_ID, SAMPLE_EMAIL);

        mockMvc.perform(post(PROFILE_ENDPOINT))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Method not allowed"));

        verifyNoInteractions(employeeService);
    }
}
