package eams.backend.attendance.service;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Evaluates server-generated attendance punch timestamps against IST ({@code Asia/Kolkata})
 * scheduled punch times and grace rules.
 */
@Service
public class AttendanceTimingService {

    private static final ZoneId ATTENDANCE_ZONE = ZoneId.of("Asia/Kolkata");
    private static final long MORNING_GRACE_MINUTES = 5L;
    private static final long NO_GRACE_MINUTES = 0L;

    private final Clock clock;

    public AttendanceTimingService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
    }

    /**
     * Evaluates the current server time from the injected {@link Clock} against the
     * scheduled time and grace threshold for the given {@link PunchType}.
     */
    public PunchTimingResult evaluate(PunchType punchType) {
        if (punchType == null) {
            throw new IllegalArgumentException("Punch type must not be null.");
        }

        Instant punchedAt = clock.instant();
        ZonedDateTime attendanceDateTime = punchedAt.atZone(ATTENDANCE_ZONE);
        LocalDate attendanceDate = attendanceDateTime.toLocalDate();
        LocalTime actualTime = attendanceDateTime.toLocalTime();

        LocalTime scheduledTime = punchType.getScheduledTime();
        LocalTime graceCutoff = scheduledTime.plusMinutes(graceMinutesFor(punchType));

        final PunchTimingStatus timingStatus;
        final int minutesEarlyOrLate;

        if (actualTime.isBefore(scheduledTime)) {
            timingStatus = PunchTimingStatus.EARLY;
            minutesEarlyOrLate = Math.toIntExact(Duration.between(actualTime, scheduledTime).toMinutes());
        } else if (!actualTime.isAfter(graceCutoff)) {
            timingStatus = PunchTimingStatus.ON_TIME;
            minutesEarlyOrLate = 0;
        } else {
            timingStatus = PunchTimingStatus.LATE;
            minutesEarlyOrLate = Math.toIntExact(Duration.between(scheduledTime, actualTime).toMinutes());
        }

        return new PunchTimingResult(
                punchedAt,
                attendanceDate,
                scheduledTime,
                timingStatus,
                minutesEarlyOrLate
        );
    }

    private static long graceMinutesFor(PunchType punchType) {
        return switch (punchType) {
            case MORNING -> MORNING_GRACE_MINUTES;
            case LUNCH, LUNCH_END, EVENING -> NO_GRACE_MINUTES;
        };
    }

    /**
     * Immutable timing evaluation result for a server-stamped attendance punch.
     */
    public record PunchTimingResult(
            Instant punchedAt,
            LocalDate attendanceDate,
            LocalTime scheduledTime,
            PunchTimingStatus timingStatus,
            int minutesEarlyOrLate
    ) {
    }
}
