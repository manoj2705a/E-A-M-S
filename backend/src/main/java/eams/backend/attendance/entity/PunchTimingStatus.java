package eams.backend.attendance.entity;

/**
 * Classifies whether an employee's attendance punch occurred early, on time, or late
 * relative to its scheduled time and applicable grace threshold.
 */
public enum PunchTimingStatus {

    EARLY,
    ON_TIME,
    LATE
}
