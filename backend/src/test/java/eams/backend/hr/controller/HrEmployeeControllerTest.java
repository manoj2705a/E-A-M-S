package eams.backend.hr.controller;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.service.AttendancePunchService;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.service.EmployeeService;
import eams.backend.exception.GlobalExceptionHandler;
import eams.backend.exception.InvalidDateRangeException;
import eams.backend.exception.ResourceNotFoundException;
import eams.backend.hr.dto.HrEmployeeListResponse;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HrEmployeeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class HrEmployeeControllerTest {

    private static final String HR_EMPLOYEES_ENDPOINT = "/api/hr/employees";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmployeeService employeeService;

    @MockitoBean
    private AttendancePunchService attendancePunchService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAsHr() {
        EmployeeUserDetails principal = new EmployeeUserDetails(
                "HR-001",
                "hr@example.test",
                "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000",
                Role.HR,
                true
        );
        principal.eraseCredentials();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities())
        );
    }

    @Test
    void shouldReturnPaginatedEmployeesForHrAndHandleEmptyList() throws Exception {
        authenticateAsHr();
        HrEmployeeListResponse emptyResponse = new HrEmployeeListResponse(
                true, "Employees fetched successfully", List.of(), 0, 20, 0L, 0, false, false);
        when(employeeService.getEmployeesForHr(null, null, null, null, 0, 20)).thenReturn(emptyResponse);

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employees").isArray())
                .andExpect(jsonPath("$.employees.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        verify(employeeService).getEmployeesForHr(null, null, null, null, 0, 20);
    }

    @Test
    void shouldForwardSearchFilterAndPaginationParamsToService() throws Exception {
        authenticateAsHr();
        EmployeeResponse.EmployeeProfile item = new EmployeeResponse.EmployeeProfile(
                "EMP-001", "Alice", "alice@example.test", "9876543210", "Engineering", Role.EMPLOYEE, true);
        HrEmployeeListResponse response = new HrEmployeeListResponse(
                true, "Employees fetched successfully", List.of(item), 1, 5, 6L, 2, false, true);
        when(employeeService.getEmployeesForHr("alice", "Engineering", Role.EMPLOYEE, true, 1, 5))
                .thenReturn(response);

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT)
                        .queryParam("search", "alice")
                        .queryParam("department", "Engineering")
                        .queryParam("role", "EMPLOYEE")
                        .queryParam("enabled", "true")
                        .queryParam("page", "1")
                        .queryParam("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees.length()").value(1))
                .andExpect(jsonPath("$.employees[0].employeeId").value("EMP-001"))
                .andExpect(jsonPath("$.employees[0].role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.employees[0].enabled").value(true))
                .andExpect(jsonPath("$.employees[0].password").doesNotExist())
                .andExpect(jsonPath("$.employees[0].id").doesNotExist())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.hasPrevious").value(true));

        verify(employeeService).getEmployeesForHr("alice", "Engineering", Role.EMPLOYEE, true, 1, 5);
    }

    @Test
    void shouldRejectInvalidPaginationAndEnumParametersWith400() throws Exception {
        authenticateAsHr();

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT).queryParam("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT).queryParam("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT).queryParam("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT).queryParam("role", "INVALID_ROLE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        verifyNoInteractions(employeeService);
    }

    @Test
    void shouldReturnSingleEmployeeDetailsAnd404WhenNotFound() throws Exception {
        authenticateAsHr();
        EmployeeResponse details = new EmployeeResponse(
                true,
                "Employee details fetched successfully",
                new EmployeeResponse.EmployeeProfile(
                        "EMP-001", "Alice", "alice@example.test", "9876543210", "Engineering", Role.EMPLOYEE, false)
        );
        when(employeeService.getEmployeeDetailsForHr("EMP-001")).thenReturn(details);
        when(employeeService.getEmployeeDetailsForHr("EMP-404"))
                .thenThrow(new ResourceNotFoundException("Employee not found"));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employee.employeeId").value("EMP-001"))
                .andExpect(jsonPath("$.employee.enabled").value(false))
                .andExpect(jsonPath("$.employee.password").doesNotExist())
                .andExpect(jsonPath("$.employee.id").doesNotExist());

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee not found"));
    }

    @Test
    void shouldRejectMissingPrincipalWith401AndPostWith405() throws Exception {
        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        authenticateAsHr();
        mockMvc.perform(post(HR_EMPLOYEES_ENDPOINT))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Method not allowed"));

        verifyNoInteractions(employeeService, attendancePunchService);
    }

    @Test
    void shouldReturnEmployeeAttendanceWithFiltersAndSafeFields() throws Exception {
        authenticateAsHr();
        Employee employee = Employee.builder()
                .id(42L)
                .employeeId("EMP-001")
                .employeeName("Alice Alpha")
                .email("alice@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password("$2a$10$secret")
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build();
        LocalDate fromDate = LocalDate.of(2026, 12, 1);
        LocalDate toDate = LocalDate.of(2026, 12, 7);
        Instant punchedAt = Instant.parse("2026-12-03T04:32:00Z");
        AttendancePunch punch = new AttendancePunch(
                employee, LocalDate.of(2026, 12, 3), PunchType.MORNING, punchedAt,
                PunchType.MORNING.getScheduledTime(), PunchTimingStatus.ON_TIME, 0,
                12.9716, 77.5946, "secret-key.png", "image/png", punchedAt);

        when(attendancePunchService.getEmployeePunchHistoryForHr("EMP-001", fromDate, toDate, PunchType.MORNING))
                .thenReturn(new AttendancePunchService.HrAttendanceHistory(employee, fromDate, toDate, List.of(punch)));

        MvcResult result = mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-001/attendance")
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-07")
                        .queryParam("punchType", "MORNING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.employeeId").value("EMP-001"))
                .andExpect(jsonPath("$.employeeName").value("Alice Alpha"))
                .andExpect(jsonPath("$.department").value("Engineering"))
                .andExpect(jsonPath("$.fromDate").value("2026-12-01"))
                .andExpect(jsonPath("$.toDate").value("2026-12-07"))
                .andExpect(jsonPath("$.punchTypeFilter").value("MORNING"))
                .andExpect(jsonPath("$.totalRecords").value(1))
                .andExpect(jsonPath("$.records[0].attendanceDate").value("2026-12-03"))
                .andExpect(jsonPath("$.records[0].punchType").value("MORNING"))
                .andExpect(jsonPath("$.records[0].punchedAt").value("2026-12-03T04:32:00Z"))
                .andExpect(jsonPath("$.records[0].timingStatus").value("ON_TIME"))
                .andExpect(jsonPath("$.records[0].photoStorageKey").doesNotExist())
                .andExpect(jsonPath("$.records[0].id").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("secret-key.png", "$2a$10$secret");
    }

    @Test
    void shouldRejectInvalidAttendanceQueryParametersAndReturn404ForMissingEmployee() throws Exception {
        authenticateAsHr();

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-001/attendance")
                        .queryParam("fromDate", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-001/attendance")
                        .queryParam("punchType", "INVALID_TYPE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        verifyNoInteractions(attendancePunchService);

        when(attendancePunchService.getEmployeePunchHistoryForHr("EMP-404", null, null, null))
                .thenThrow(new ResourceNotFoundException("Employee not found"));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-404/attendance"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee not found"));
    }

    @Test
    void shouldAccept365And1DayHrAttendanceRangesAndReturn400WhenExceeding365Days() throws Exception {
        authenticateAsHr();
        Employee employee = Employee.builder()
                .id(42L)
                .employeeId("EMP-001")
                .employeeName("Alice Alpha")
                .email("alice@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password("$2a$10$secret")
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build();
        LocalDate start365 = LocalDate.of(2026, 1, 1);
        LocalDate end365 = LocalDate.of(2026, 12, 31);
        LocalDate end366 = LocalDate.of(2027, 1, 1);
        LocalDate singleDay = LocalDate.of(2026, 12, 3);

        when(attendancePunchService.getEmployeePunchHistoryForHr("EMP-001", start365, end365, null))
                .thenReturn(new AttendancePunchService.HrAttendanceHistory(employee, start365, end365, List.of()));
        when(attendancePunchService.getEmployeePunchHistoryForHr("EMP-001", singleDay, singleDay, null))
                .thenReturn(new AttendancePunchService.HrAttendanceHistory(employee, singleDay, singleDay, List.of()));
        when(attendancePunchService.getEmployeePunchHistoryForHr("EMP-001", start365, end366, null))
                .thenThrow(new InvalidDateRangeException("Attendance history date range cannot exceed 365 days."));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-001/attendance")
                        .queryParam("fromDate", "2026-01-01")
                        .queryParam("toDate", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.totalRecords").value(0));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-001/attendance")
                        .queryParam("fromDate", "2026-12-03")
                        .queryParam("toDate", "2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.totalRecords").value(0));

        mockMvc.perform(get(HR_EMPLOYEES_ENDPOINT + "/EMP-001/attendance")
                        .queryParam("fromDate", "2026-01-01")
                        .queryParam("toDate", "2027-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Attendance history date range cannot exceed 365 days."));
    }
}
