package eams.backend.hr.controller;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.employee.entity.Role;
import eams.backend.exception.GlobalExceptionHandler;
import eams.backend.hr.dto.HrDashboardResponse;
import eams.backend.hr.service.HrDashboardService;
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

import java.time.LocalDate;
import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HrDashboardController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class HrDashboardControllerTest {

    private static final String DASHBOARD_ENDPOINT = "/api/hr/dashboard";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HrDashboardService hrDashboardService;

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
    void shouldReturnDashboardStatisticsForAuthenticatedHrPrincipal() throws Exception {
        authenticateAsHr();
        HrDashboardResponse expected = HrDashboardResponse.of(
                new HrDashboardResponse.DashboardData(
                        LocalDate.of(2026, 12, 7),
                        new HrDashboardResponse.EmployeeStats(10L, 8L, 2L),
                        new HrDashboardResponse.TodayAttendanceSummary(
                                6L,
                                11L,
                                Map.of(
                                        PunchType.MORNING, 6L,
                                        PunchType.LUNCH, 3L,
                                        PunchType.LUNCH_END, 2L,
                                        PunchType.EVENING, 0L
                                ),
                                Map.of(
                                        PunchTimingStatus.EARLY, 1L,
                                        PunchTimingStatus.ON_TIME, 8L,
                                        PunchTimingStatus.LATE, 2L
                                )
                        )
                )
        );
        when(hrDashboardService.getDashboardSummary()).thenReturn(expected);

        mockMvc.perform(get(DASHBOARD_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("HR dashboard fetched successfully"))
                .andExpect(jsonPath("$.dashboard.attendanceDate").value("2026-12-07"))
                .andExpect(jsonPath("$.dashboard.employees.totalEmployees").value(10))
                .andExpect(jsonPath("$.dashboard.employees.enabledEmployees").value(8))
                .andExpect(jsonPath("$.dashboard.employees.disabledEmployees").value(2))
                .andExpect(jsonPath("$.dashboard.todayAttendance.presentToday").value(6))
                .andExpect(jsonPath("$.dashboard.todayAttendance.totalPunchesToday").value(11))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.MORNING").value(6))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.LUNCH").value(3))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.LUNCH_END").value(2))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByType.EVENING").value(0))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByTimingStatus.EARLY").value(1))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByTimingStatus.ON_TIME").value(8))
                .andExpect(jsonPath("$.dashboard.todayAttendance.punchesByTimingStatus.LATE").value(2));

        verify(hrDashboardService).getDashboardSummary();
    }

    @Test
    void shouldFailClosedWith401WhenPrincipalIsMissing() throws Exception {
        mockMvc.perform(get(DASHBOARD_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(hrDashboardService);
    }

    @Test
    void shouldReturn405WhenPostingToDashboardEndpoint() throws Exception {
        authenticateAsHr();

        mockMvc.perform(post(DASHBOARD_ENDPOINT))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Method not allowed"));

        verifyNoInteractions(hrDashboardService);
    }
}
