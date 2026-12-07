package eams.backend.attendance.entity;

import java.time.LocalTime;

/**
 * Defines the four scheduled daily attendance punches and their target server local times.
 */
public enum PunchType {

    MORNING(LocalTime.of(10, 0)),
    LUNCH(LocalTime.of(13, 30)),
    LUNCH_END(LocalTime.of(14, 10)),
    EVENING(LocalTime.of(19, 0));

    private final LocalTime scheduledTime;

    PunchType(LocalTime scheduledTime) {
        this.scheduledTime = scheduledTime;
    }

    public LocalTime getScheduledTime() {
        return scheduledTime;
    }
}
