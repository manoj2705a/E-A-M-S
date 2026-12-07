package eams.backend.hr.controller;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.repository.AttendanceReportRow;
import eams.backend.attendance.repository.DailyPunchAggregate;
import eams.backend.attendance.service.AttendancePunchService;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.employee.entity.Role;
import eams.backend.exception.GlobalExceptionHandler;
import eams.backend.hr.dto.HrAttendanceReportResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HrAttendanceController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class HrAttendanceControllerTest {

    private static final String REPORTS_ENDPOINT = "/api/hr/attendance/reports";

    @Autowired
    private MockMvc mockMvc;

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
    void shouldReturnAttendanceReportForHrWithFiltersAndSummary() throws Exception {
        authenticateAsHr();
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 7);
        AttendanceReportRow row = new AttendanceReportRow(
                "EMP-001",
                "Alice Alpha",
                "Engineering",
                LocalDate.of(2026, 12, 3),
                PunchType.MORNING,
                Instant.parse("2026-12-03T04:32:00Z"),
                LocalTime.of(10, 0),
                PunchTimingStatus.ON_TIME,
                0
        );
        HrAttendanceReportResponse expected = HrAttendanceReportResponse.from(
                from,
                to,
                new HrAttendanceReportResponse.ReportFilters("EMP-001", "Engineering", PunchType.MORNING, PunchTimingStatus.ON_TIME),
                1L,
                DailyPunchAggregate.summarize(List.of(new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.ON_TIME, 1L))),
                new PageImpl<>(List.of(row), PageRequest.of(0, 10), 1L)
        );
        when(attendancePunchService.generateAttendanceReport(
                from, to, "EMP-001", "Engineering", PunchType.MORNING, PunchTimingStatus.ON_TIME, 0, 10))
                .thenReturn(expected);

        mockMvc.perform(get(REPORTS_ENDPOINT)
                        .queryParam("fromDate", "2026-12-01")
                        .queryParam("toDate", "2026-12-07")
                        .queryParam("employeeId", "EMP-001")
                        .queryParam("department", "Engineering")
                        .queryParam("punchType", "MORNING")
                        .queryParam("timingStatus", "ON_TIME")
                        .queryParam("page", "0")
                        .queryParam("size", "10"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.summary.totalPunchRecords").value(1))
                .andExpect(jsonPath("$.summary.distinctEmployeesWithAttendance").value(1))
                .andExpect(jsonPath("$.summary.punchesByType.MORNING").value(1))
                .andExpect(jsonPath("$.summary.punchesByTimingStatus.ON_TIME").value(1))
                .andExpect(jsonPath("$.records.length()").value(1))
                .andExpect(jsonPath("$.records[0].employeeId").value("EMP-001"))
                .andExpect(jsonPath("$.records[0].employeeName").value("Alice Alpha"))
                .andExpect(jsonPath("$.records[0].latitude").doesNotExist())
                .andExpect(jsonPath("$.records[0].photoStorageKey").doesNotExist())
                .andExpect(jsonPath("$.records[0].id").doesNotExist());

        verify(attendancePunchService).generateAttendanceReport(
                from, to, "EMP-001", "Engineering", PunchType.MORNING, PunchTimingStatus.ON_TIME, 0, 10);
    }

    @Test
    void shouldRejectInvalidReportQueryParametersWith400() throws Exception {
        authenticateAsHr();

        mockMvc.perform(get(REPORTS_ENDPOINT).queryParam("fromDate", "bad-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        mockMvc.perform(get(REPORTS_ENDPOINT).queryParam("punchType", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get(REPORTS_ENDPOINT).queryParam("timingStatus", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get(REPORTS_ENDPOINT).queryParam("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get(REPORTS_ENDPOINT).queryParam("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(attendancePunchService);
    }

    @Test
    void shouldRejectMissingPrincipalWith401AndPostWith405() throws Exception {
        mockMvc.perform(get(REPORTS_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        authenticateAsHr();
        mockMvc.perform(post(REPORTS_ENDPOINT))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Method not allowed"));

        verifyNoInteractions(attendancePunchService);
    }
}
