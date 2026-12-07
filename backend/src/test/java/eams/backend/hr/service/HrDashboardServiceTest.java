package eams.backend.hr.service;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.repository.AttendancePunchRepository;
import eams.backend.attendance.repository.DailyPunchAggregate;
import eams.backend.employee.repository.EmployeeAccountCounts;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.hr.dto.HrDashboardResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HrDashboardServiceTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");
    // 2026-12-06T19:00:00Z = 2026-12-07T00:30:00+05:30 (IST rollover)
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-06T19:00:00Z");
    private static final LocalDate EXPECTED_IST_DATE = LocalDate.of(2026, 12, 7);

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private AttendancePunchRepository attendancePunchRepository;

    private HrDashboardService hrDashboardService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_INSTANT, IST_ZONE);
        hrDashboardService = new HrDashboardService(employeeRepository, attendancePunchRepository, fixedClock);
    }

    @Test
    void shouldReturnZeroMetricsWhenEmployeeAndAttendanceDatabasesAreEmpty() {
        when(employeeRepository.fetchAccountCounts()).thenReturn(new EmployeeAccountCounts(0L, 0L, 0L));
        when(attendancePunchRepository.countDistinctEmployeesByAttendanceDate(EXPECTED_IST_DATE)).thenReturn(0L);
        when(attendancePunchRepository.summarizePunchesByDate(EXPECTED_IST_DATE)).thenReturn(List.of());

        HrDashboardResponse response = hrDashboardService.getDashboardSummary();

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("HR dashboard fetched successfully");
        assertThat(response.dashboard().attendanceDate()).isEqualTo(EXPECTED_IST_DATE);
        assertThat(response.dashboard().employees()).isEqualTo(new HrDashboardResponse.EmployeeStats(0L, 0L, 0L));
        assertThat(response.dashboard().todayAttendance().presentToday()).isZero();
        assertThat(response.dashboard().todayAttendance().totalPunchesToday()).isZero();
        assertThat(response.dashboard().todayAttendance().punchesByType())
                .containsEntry(PunchType.MORNING, 0L)
                .containsEntry(PunchType.LUNCH, 0L)
                .containsEntry(PunchType.LUNCH_END, 0L)
                .containsEntry(PunchType.EVENING, 0L);
        assertThat(response.dashboard().todayAttendance().punchesByTimingStatus())
                .containsEntry(PunchTimingStatus.EARLY, 0L)
                .containsEntry(PunchTimingStatus.ON_TIME, 0L)
                .containsEntry(PunchTimingStatus.LATE, 0L);
    }

    @Test
    void shouldReturnEmployeeCountsAndZeroAttendanceWhenAttendanceRecordsAreEmpty() {
        when(employeeRepository.fetchAccountCounts()).thenReturn(new EmployeeAccountCounts(12L, 10L, 2L));
        when(attendancePunchRepository.countDistinctEmployeesByAttendanceDate(EXPECTED_IST_DATE)).thenReturn(0L);
        when(attendancePunchRepository.summarizePunchesByDate(EXPECTED_IST_DATE)).thenReturn(List.of());

        HrDashboardResponse response = hrDashboardService.getDashboardSummary();

        assertThat(response.dashboard().employees().totalEmployees()).isEqualTo(12L);
        assertThat(response.dashboard().employees().enabledEmployees()).isEqualTo(10L);
        assertThat(response.dashboard().employees().disabledEmployees()).isEqualTo(2L);
        assertThat(response.dashboard().todayAttendance().presentToday()).isZero();
        assertThat(response.dashboard().todayAttendance().totalPunchesToday()).isZero();
    }

    @Test
    void shouldAggregatePunchTypesAndTimingStatusesAccuratelyForIstDate() {
        when(employeeRepository.fetchAccountCounts()).thenReturn(new EmployeeAccountCounts(5L, 4L, 1L));
        when(attendancePunchRepository.countDistinctEmployeesByAttendanceDate(EXPECTED_IST_DATE)).thenReturn(3L);
        when(attendancePunchRepository.summarizePunchesByDate(EXPECTED_IST_DATE)).thenReturn(List.of(
                new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.ON_TIME, 2L),
                new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.LATE, 1L),
                new DailyPunchAggregate(PunchType.LUNCH, PunchTimingStatus.EARLY, 1L),
                new DailyPunchAggregate(PunchType.EVENING, PunchTimingStatus.ON_TIME, 2L)
        ));

        HrDashboardResponse response = hrDashboardService.getDashboardSummary();
        HrDashboardResponse.TodayAttendanceSummary today = response.dashboard().todayAttendance();

        assertThat(today.presentToday()).isEqualTo(3L);
        assertThat(today.totalPunchesToday()).isEqualTo(6L);
        assertThat(today.punchesByType())
                .containsEntry(PunchType.MORNING, 3L)
                .containsEntry(PunchType.LUNCH, 1L)
                .containsEntry(PunchType.LUNCH_END, 0L)
                .containsEntry(PunchType.EVENING, 2L);
        assertThat(today.punchesByTimingStatus())
                .containsEntry(PunchTimingStatus.EARLY, 1L)
                .containsEntry(PunchTimingStatus.ON_TIME, 4L)
                .containsEntry(PunchTimingStatus.LATE, 1L);

        verify(employeeRepository).fetchAccountCounts();
        verify(attendancePunchRepository).countDistinctEmployeesByAttendanceDate(EXPECTED_IST_DATE);
        verify(attendancePunchRepository).summarizePunchesByDate(EXPECTED_IST_DATE);
    }

    @Test
    void shouldHandleNullRepositoryReturnsGracefully() {
        when(employeeRepository.fetchAccountCounts()).thenReturn(null);
        when(attendancePunchRepository.countDistinctEmployeesByAttendanceDate(EXPECTED_IST_DATE)).thenReturn(0L);
        when(attendancePunchRepository.summarizePunchesByDate(EXPECTED_IST_DATE)).thenReturn(null);

        HrDashboardResponse response = hrDashboardService.getDashboardSummary();

        assertThat(response.dashboard().employees()).isEqualTo(new HrDashboardResponse.EmployeeStats(0L, 0L, 0L));
        assertThat(response.dashboard().todayAttendance().totalPunchesToday()).isZero();
    }
}
