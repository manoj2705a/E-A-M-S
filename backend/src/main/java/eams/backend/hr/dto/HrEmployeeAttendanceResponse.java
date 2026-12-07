package eams.backend.hr.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.service.AttendancePunchService;
import eams.backend.employee.entity.Employee;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

/**
 * Immutable response DTO containing chronological attendance punch records for one employee
 * viewed by an authenticated HR user. Excludes internal DB IDs, credentials, and photo paths.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record HrEmployeeAttendanceResponse(
        boolean success,
        String message,
        String employeeId,
        String employeeName,
        String department,
        LocalDate fromDate,
        LocalDate toDate,
        PunchType punchTypeFilter,
        int totalRecords,
        List<AttendanceRecord> records
) {

    public HrEmployeeAttendanceResponse {
        records = records == null ? List.of() : List.copyOf(records);
    }

    public static HrEmployeeAttendanceResponse from(
            AttendancePunchService.HrAttendanceHistory history,
            PunchType punchTypeFilter) {
        Objects.requireNonNull(history, "Attendance history must not be null.");
        Employee employee = history.employee();
        List<AttendanceRecord> mappedRecords = history.punches().stream()
                .map(AttendanceRecord::from)
                .toList();

        return new HrEmployeeAttendanceResponse(
                true,
                "Employee attendance fetched successfully",
                employee.getEmployeeId(),
                employee.getEmployeeName(),
                employee.getDepartment(),
                history.fromDate(),
                history.toDate(),
                punchTypeFilter,
                mappedRecords.size(),
                mappedRecords
        );
    }

    @Override
    public String toString() {
        return "HrEmployeeAttendanceResponse["
                + "success=" + success
                + ", message=" + message
                + ", employeeId=[PROTECTED]"
                + ", employeeName=[PROTECTED]"
                + ", department=[PROTECTED]"
                + ", fromDate=" + fromDate
                + ", toDate=" + toDate
                + ", punchTypeFilter=" + punchTypeFilter
                + ", totalRecords=" + totalRecords
                + ", records=[PROTECTED, count=" + records.size() + "]"
                + "]";
    }

    /**
     * Safe subset of recorded punch attributes exposed to HR.
     */
    public record AttendanceRecord(
            LocalDate attendanceDate,
            PunchType punchType,
            Instant punchedAt,
            LocalTime scheduledTime,
            PunchTimingStatus timingStatus,
            Integer minutesEarlyOrLate
    ) {
        public static AttendanceRecord from(AttendancePunch punch) {
            Objects.requireNonNull(punch, "Attendance punch must not be null.");
            return new AttendanceRecord(
                    punch.getAttendanceDate(),
                    punch.getPunchType(),
                    punch.getPunchedAt(),
                    punch.getScheduledTime(),
                    punch.getTimingStatus(),
                    punch.getMinutesEarlyOrLate()
            );
        }
    }
}
