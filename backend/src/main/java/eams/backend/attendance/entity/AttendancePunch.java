package eams.backend.attendance.entity;

import eams.backend.employee.entity.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

/**
 * JPA entity representing a single scheduled attendance punch recorded for an {@link Employee}
 * on an IST business date. Enforces one punch per employee, date, and {@link PunchType}.
 */
@Entity
@Table(
        name = "attendance_punches",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_attendance_punches_employee_date_type",
                        columnNames = {"employee_id", "attendance_date", "punch_type"}
                )
        },
        indexes = {
                @Index(name = "idx_attendance_punches_date", columnList = "attendance_date"),
                @Index(name = "idx_attendance_punches_employee_id", columnList = "employee_id")
        }
)
public class AttendancePunch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "employee_id",
            referencedColumnName = "id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendance_punches_employee")
    )
    private Employee employee;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "punch_type", nullable = false, length = 20)
    private PunchType punchType;

    @Column(name = "punched_at", nullable = false)
    private Instant punchedAt;

    @Column(name = "scheduled_time", nullable = false)
    private LocalTime scheduledTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "timing_status", nullable = false, length = 20)
    private PunchTimingStatus timingStatus;

    @Column(name = "minutes_early_or_late", nullable = false)
    private Integer minutesEarlyOrLate;

    @Column(name = "latitude", nullable = false)
    private Double latitude;

    @Column(name = "longitude", nullable = false)
    private Double longitude;

    @Column(name = "photo_storage_key", nullable = false, length = 255)
    private String photoStorageKey;

    @Column(name = "photo_content_type", nullable = false, length = 100)
    private String photoContentType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AttendancePunch() {
    }

    public AttendancePunch(
            Employee employee,
            LocalDate attendanceDate,
            PunchType punchType,
            Instant punchedAt,
            LocalTime scheduledTime,
            PunchTimingStatus timingStatus,
            Integer minutesEarlyOrLate,
            Double latitude,
            Double longitude,
            String photoStorageKey,
            String photoContentType,
            Instant createdAt) {
        this.employee = Objects.requireNonNull(employee, "Employee must not be null.");
        this.attendanceDate = Objects.requireNonNull(attendanceDate, "Attendance date must not be null.");
        this.punchType = Objects.requireNonNull(punchType, "Punch type must not be null.");
        this.punchedAt = Objects.requireNonNull(punchedAt, "Punched timestamp must not be null.");
        this.scheduledTime = Objects.requireNonNull(scheduledTime, "Scheduled time must not be null.");
        this.timingStatus = Objects.requireNonNull(timingStatus, "Timing status must not be null.");
        if (minutesEarlyOrLate == null || minutesEarlyOrLate < 0) {
            throw new IllegalArgumentException("Minutes early or late must be non-negative.");
        }
        this.minutesEarlyOrLate = minutesEarlyOrLate;
        this.latitude = Objects.requireNonNull(latitude, "Latitude must not be null.");
        this.longitude = Objects.requireNonNull(longitude, "Longitude must not be null.");
        if (photoStorageKey == null || photoStorageKey.isBlank()) {
            throw new IllegalArgumentException("Photo storage key must not be blank.");
        }
        this.photoStorageKey = photoStorageKey;
        if (photoContentType == null || photoContentType.isBlank()) {
            throw new IllegalArgumentException("Photo content type must not be blank.");
        }
        this.photoContentType = photoContentType;
        this.createdAt = Objects.requireNonNull(createdAt, "Created timestamp must not be null.");
    }

    public Long getId() {
        return id;
    }

    public Employee getEmployee() {
        return employee;
    }

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public PunchType getPunchType() {
        return punchType;
    }

    public Instant getPunchedAt() {
        return punchedAt;
    }

    public LocalTime getScheduledTime() {
        return scheduledTime;
    }

    public PunchTimingStatus getTimingStatus() {
        return timingStatus;
    }

    public Integer getMinutesEarlyOrLate() {
        return minutesEarlyOrLate;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getPhotoStorageKey() {
        return photoStorageKey;
    }

    public String getPhotoContentType() {
        return photoContentType;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AttendancePunch other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "AttendancePunch["
                + "id=" + id
                + ", attendanceDate=" + attendanceDate
                + ", punchType=" + punchType
                + ", punchedAt=" + punchedAt   
                + ", scheduledTime=" + scheduledTime
                + ", timingStatus=" + timingStatus
                + ", minutesEarlyOrLate=" + minutesEarlyOrLate
                + ", employee=[PROTECTED]"
                + ", latitude=[PROTECTED]"  
                + ", longitude=[PROTECTED]"
                + ", photoStorageKey=[PROTECTED]"
                + "]";
    }
}
