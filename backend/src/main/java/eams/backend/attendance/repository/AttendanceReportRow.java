package eams.backend.attendance.repository;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Projection record for safe HR attendance report rows without exposing sensitive employee
 * or storage internals.
 */
public record AttendanceReportRow(
        String employeeId,
        String employeeName,
        String department,
        LocalDate attendanceDate,
        PunchType punchType,
        Instant punchedAt,
        LocalTime scheduledTime,
        PunchTimingStatus timingStatus,
        Integer minutesEarlyOrLate
) {
}
