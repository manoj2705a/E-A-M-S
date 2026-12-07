package eams.backend.hr.service;

import eams.backend.attendance.repository.AttendancePunchRepository;
import eams.backend.attendance.repository.DailyPunchAggregate;
import eams.backend.employee.repository.EmployeeAccountCounts;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.hr.dto.HrDashboardResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Service aggregating verifiable employee and today's IST attendance statistics for the HR dashboard.
 */
@Service
public class HrDashboardService {

    private final EmployeeRepository employeeRepository;
    private final AttendancePunchRepository attendancePunchRepository;
    private final Clock attendanceClock;

    public HrDashboardService(
            EmployeeRepository employeeRepository,
            AttendancePunchRepository attendancePunchRepository,
            @Qualifier("attendanceClock") Clock attendanceClock) {
        this.employeeRepository = Objects.requireNonNull(
                employeeRepository, "EmployeeRepository must not be null.");
        this.attendancePunchRepository = Objects.requireNonNull(
                attendancePunchRepository, "AttendancePunchRepository must not be null.");
        this.attendanceClock = Objects.requireNonNull(
                attendanceClock, "Attendance Clock must not be null.");
    }

    /**
     * Computes aggregate employee counts and today's IST attendance punch summary using
     * read-only aggregate repository queries.
     */
    @Transactional(readOnly = true)
    public HrDashboardResponse getDashboardSummary() {
        LocalDate today = LocalDate.now(attendanceClock);

        EmployeeAccountCounts accountCounts = employeeRepository.fetchAccountCounts();
        if (accountCounts == null) {
            accountCounts = new EmployeeAccountCounts(0L, 0L, 0L);
        }

        long presentToday = attendancePunchRepository.countDistinctEmployeesByAttendanceDate(today);
        DailyPunchAggregate.AggregatedPunchCounts punchCounts =
                DailyPunchAggregate.summarize(attendancePunchRepository.summarizePunchesByDate(today));

        HrDashboardResponse.EmployeeStats employeeStats = new HrDashboardResponse.EmployeeStats(
                accountCounts.totalEmployees(),
                accountCounts.enabledEmployees(),
                accountCounts.disabledEmployees()
        );

        HrDashboardResponse.TodayAttendanceSummary todaySummary = new HrDashboardResponse.TodayAttendanceSummary(
                presentToday,
                punchCounts.totalPunches(),
                punchCounts.punchesByType(),
                punchCounts.punchesByTimingStatus()
        );

        return HrDashboardResponse.of(
                new HrDashboardResponse.DashboardData(today, employeeStats, todaySummary)
        );
    }
}
