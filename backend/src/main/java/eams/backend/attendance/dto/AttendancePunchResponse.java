package eams.backend.attendance.dto;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Immutable response DTO representing a recorded attendance punch without exposing
 * employee credentials, internal storage keys, or server filesystem paths.
 */
public record AttendancePunchResponse(
        Long id,
        LocalDate attendanceDate,
        PunchType punchType,
        Instant punchedAt,
        LocalTime scheduledTime,
        PunchTimingStatus timingStatus,
        Integer minutesEarlyOrLate,
        Double latitude,
        Double longitude,
        String photoUrl
) {

    /**
     * Maps an {@link AttendancePunch} entity and authenticated photo retrieval URL into
     * an {@link AttendancePunchResponse}.
     */
    public static AttendancePunchResponse from(AttendancePunch punch, String photoUrl) {
        Objects.requireNonNull(punch, "Attendance punch must not be null.");
        return new AttendancePunchResponse(
                punch.getId(),
                punch.getAttendanceDate(),
                punch.getPunchType(),
                punch.getPunchedAt(),
                punch.getScheduledTime(),
                punch.getTimingStatus(),
                punch.getMinutesEarlyOrLate(),
                punch.getLatitude(),
                punch.getLongitude(),
                photoUrl
        );
    }

    @Override
    public String toString() {
        return "AttendancePunchResponse["
                + "id=" + id
                + ", attendanceDate=" + attendanceDate
                + ", punchType=" + punchType
                + ", punchedAt=" + punchedAt
                + ", scheduledTime=" + scheduledTime
                + ", timingStatus=" + timingStatus
                + ", minutesEarlyOrLate=" + minutesEarlyOrLate
                + ", latitude=[PROTECTED]"
                + ", longitude=[PROTECTED]"
                + ", photoUrl=[PROTECTED]"
                + "]";
    }
}
