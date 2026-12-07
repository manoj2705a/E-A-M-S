package eams.backend.hr.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.repository.AttendanceReportRow;
import eams.backend.attendance.repository.DailyPunchAggregate;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable response DTO for HR attendance reports containing verifiable punch/employee summary
 * metrics, pagination metadata, and chronologically ordered attendance rows.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record HrAttendanceReportResponse(
        boolean success,
        String message,
        LocalDate fromDate,
        LocalDate toDate,
        ReportFilters filters,
        ReportSummary summary,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious,
        List<AttendanceReportRow> records
) {

    public HrAttendanceReportResponse {
        records = records == null ? List.of() : List.copyOf(records);
    }

    public static HrAttendanceReportResponse from(
            LocalDate fromDate,
            LocalDate toDate,
            ReportFilters filters,
            long distinctEmployeesWithAttendance,
            DailyPunchAggregate.AggregatedPunchCounts punchCounts,
            Page<AttendanceReportRow> recordPage) {
        Objects.requireNonNull(fromDate, "From date must not be null.");
        Objects.requireNonNull(toDate, "To date must not be null.");
        Objects.requireNonNull(filters, "Report filters must not be null.");
        Objects.requireNonNull(punchCounts, "Aggregated punch counts must not be null.");
        Objects.requireNonNull(recordPage, "Record page must not be null.");

        ReportSummary summary = new ReportSummary(
                punchCounts.totalPunches(),
                distinctEmployeesWithAttendance,
                punchCounts.punchesByType(),
                punchCounts.punchesByTimingStatus()
        );

        return new HrAttendanceReportResponse(
                true,
                "Attendance report generated successfully",
                fromDate,
                toDate,
                filters,
                summary,
                recordPage.getNumber(),
                recordPage.getSize(),
                recordPage.getTotalElements(),
                recordPage.getTotalPages(),
                recordPage.hasNext(),
                recordPage.hasPrevious(),
                recordPage.getContent()
        );
    }

    @Override
    public String toString() {
        return "HrAttendanceReportResponse["
                + "success=" + success
                + ", message=" + message
                + ", fromDate=" + fromDate
                + ", toDate=" + toDate
                + ", filters=[PROTECTED]"
                + ", summary=" + summary
                + ", page=" + page
                + ", size=" + size
                + ", totalElements=" + totalElements
                + ", totalPages=" + totalPages
                + ", hasNext=" + hasNext
                + ", hasPrevious=" + hasPrevious
                + ", records=[PROTECTED, count=" + records.size() + "]"
                + "]";
    }

    /**
     * Applied optional filter criteria for the generated report.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ReportFilters(
            String employeeId,
            String department,
            PunchType punchType,
            PunchTimingStatus timingStatus
    ) {
        @Override
        public String toString() {
            return "ReportFilters[employeeId=[PROTECTED], department=[PROTECTED], punchType="
                    + punchType + ", timingStatus=" + timingStatus + "]";
        }
    }

    /**
     * Verifiable summary counts across all matching punch records.
     */
    public record ReportSummary(
            long totalPunchRecords,
            long distinctEmployeesWithAttendance,
            Map<PunchType, Long> punchesByType,
            Map<PunchTimingStatus, Long> punchesByTimingStatus
    ) {
        public ReportSummary {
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
