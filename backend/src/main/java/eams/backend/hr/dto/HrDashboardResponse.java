package eams.backend.hr.dto;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable response DTO containing verifiable HR dashboard statistics derived from
 * persisted employee accounts and IST-scoped daily attendance punches.
 */
public record HrDashboardResponse(
        boolean success,
        String message,
        DashboardData dashboard
) {

    public static HrDashboardResponse of(DashboardData dashboard) {
        Objects.requireNonNull(dashboard, "Dashboard data must not be null.");
        return new HrDashboardResponse(true, "HR dashboard fetched successfully", dashboard);
    }

    /**
     * Top-level HR dashboard metrics payload.
     */
    public record DashboardData(
            LocalDate attendanceDate,
            EmployeeStats employees,
            TodayAttendanceSummary todayAttendance
    ) {
        public DashboardData {
            Objects.requireNonNull(attendanceDate, "Attendance date must not be null.");
            Objects.requireNonNull(employees, "Employee stats must not be null.");
            Objects.requireNonNull(todayAttendance, "Today attendance summary must not be null.");
        }
    }

    /**
     * Aggregate employee account counts.
     */
    public record EmployeeStats(
            long totalEmployees,
            long enabledEmployees,
            long disabledEmployees
    ) {
    }

    /**
     * Aggregate attendance punch statistics for the current IST business date.
     */
    public record TodayAttendanceSummary(
            long presentToday,
            long totalPunchesToday,
            Map<PunchType, Long> punchesByType,
            Map<PunchTimingStatus, Long> punchesByTimingStatus
    ) {
        public TodayAttendanceSummary {
            EnumMap<PunchType, Long> safeByType = new EnumMap<>(PunchType.class);
            for (PunchType type : PunchType.values()) {
                long count = punchesByType != null ? punchesByType.getOrDefault(type, 0L) : 0L;
                safeByType.put(type, Math.max(0L, count));
            }
            punchesByType = Collections.unmodifiableMap(safeByType);

            EnumMap<PunchTimingStatus, Long> safeByStatus = new EnumMap<>(PunchTimingStatus.class);
            for (PunchTimingStatus status : PunchTimingStatus.values()) {
                long count = punchesByTimingStatus != null ? punchesByTimingStatus.getOrDefault(status, 0L) : 0L;
                safeByStatus.put(status, Math.max(0L, count));
            }
            punchesByTimingStatus = Collections.unmodifiableMap(safeByStatus);
        }
    }
}
