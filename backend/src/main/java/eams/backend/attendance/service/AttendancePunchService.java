package eams.backend.attendance.service;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.repository.AttendancePunchRepository;
import eams.backend.attendance.repository.AttendanceReportRow;
import eams.backend.attendance.repository.DailyPunchAggregate;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.exception.DuplicateResourceException;
import eams.backend.exception.InvalidDateRangeException;
import eams.backend.exception.ResourceNotFoundException;
import eams.backend.hr.dto.HrAttendanceReportResponse;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Coordinates validation, server-side timing evaluation, photo storage, and persistence
 * for employee daily attendance punches.
 */
@Service
public class AttendancePunchService {

    private static final Pattern ATTENDANCE_UNIQUE_CONSTRAINT_PATTERN = Pattern.compile(
            "^(?:[a-z0-9_]+\\.)*uk_attendance_punches_employee_date_type(?:(?:\\s+|_)index_[a-z0-9_]+)?$"
    );
    private static final int MAX_EXCEPTION_CAUSE_DEPTH = 16;
    private static final long DEFAULT_HISTORY_LOOKBACK_DAYS = 29L;
    private static final long MAX_HISTORY_RANGE_DAYS = 365L;
    private static final String MAX_HISTORY_RANGE_EXCEEDED_MESSAGE =
            "Attendance history date range cannot exceed 365 days.";
    private static final int MAX_REPORT_PAGE_SIZE = 100;
    private static final int MAX_EMPLOYEE_ID_LENGTH = 50;
    private static final int MAX_DEPARTMENT_LENGTH = 100;
    private static final Pattern EMPLOYEE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]+$");
    private static final Set<String> ALLOWED_PHOTO_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );
    private static final double MIN_LATITUDE = -90.0;
    private static final double MAX_LATITUDE = 90.0;
    private static final double MIN_LONGITUDE = -180.0;
    private static final double MAX_LONGITUDE = 180.0;

    private final AttendancePunchRepository attendancePunchRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceTimingService attendanceTimingService;
    private final PunchPhotoStorageService punchPhotoStorageService;
    private final Clock attendanceClock;

    public AttendancePunchService(
            AttendancePunchRepository attendancePunchRepository,
            EmployeeRepository employeeRepository,
            AttendanceTimingService attendanceTimingService,
            PunchPhotoStorageService punchPhotoStorageService,
            @Qualifier("attendanceClock") Clock attendanceClock) {
        this.attendancePunchRepository = Objects.requireNonNull(
                attendancePunchRepository, "AttendancePunchRepository must not be null.");
        this.employeeRepository = Objects.requireNonNull(
                employeeRepository, "EmployeeRepository must not be null.");
        this.attendanceTimingService = Objects.requireNonNull(
                attendanceTimingService, "AttendanceTimingService must not be null.");
        this.punchPhotoStorageService = Objects.requireNonNull(
                punchPhotoStorageService, "PunchPhotoStorageService must not be null.");
        this.attendanceClock = Objects.requireNonNull(
                attendanceClock, "Attendance Clock must not be null.");
    }

    /**
     * Records one attendance punch for the authenticated employee identified by {@code employeeId}.
     * Evaluates timing strictly from server time, checks for duplicate punches before storing
     * the photo, and cleans up any newly stored photo if persistence fails.
     */
    @Transactional
    public AttendancePunch recordPunch(
            String employeeId,
            PunchType punchType,
            MultipartFile photo,
            Double latitude,
            Double longitude) {
        String normalizedEmployeeId = validateInputs(employeeId, punchType, photo, latitude, longitude);

        Employee employee = resolveEmployeeByEmployeeId(normalizedEmployeeId);

        AttendanceTimingService.PunchTimingResult timing = attendanceTimingService.evaluate(punchType);

        if (attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                employee.getId(), timing.attendanceDate(), punchType)) {
            throw new DuplicateResourceException("Attendance punch already recorded for today.");
        }

        PunchPhotoStorageService.StoredPhoto storedPhoto = punchPhotoStorageService.store(photo);
        try {
            Instant createdAt = attendanceClock.instant();
            if (createdAt == null) {
                createdAt = timing.punchedAt();
            }

            AttendancePunch punch = new AttendancePunch(
                    employee,
                    timing.attendanceDate(),
                    punchType,
                    timing.punchedAt(),
                    timing.scheduledTime(),
                    timing.timingStatus(),
                    timing.minutesEarlyOrLate(),
                    latitude,
                    longitude,
                    storedPhoto.photoStorageKey(),
                    storedPhoto.photoContentType(),
                    createdAt
            );
            return attendancePunchRepository.saveAndFlush(punch);
        } catch (DataIntegrityViolationException ex) {
            deletePhotoBestEffort(storedPhoto.photoStorageKey());
            if (isAttendanceUniqueConstraintViolation(ex)) {
                throw new DuplicateResourceException("Attendance punch already recorded for today.");
            }
            throw ex;
        } catch (RuntimeException ex) {
            deletePhotoBestEffort(storedPhoto.photoStorageKey());
            throw ex;
        }
    }

    /**
     * Retrieves chronological attendance punches for the authenticated employee identified by
     * {@code employeeId} within the resolved inclusive date range.
     */
    @Transactional(readOnly = true)
    public List<AttendancePunch> getEmployeePunchHistory(
            String employeeId,
            LocalDate startDate,
            LocalDate endDate) {
        String normalizedEmployeeId = requireEmployeeId(employeeId);
        DateRange range = resolveHistoryDateRange(startDate, endDate);
        Employee employee = resolveEmployeeByEmployeeId(normalizedEmployeeId);
        return attendancePunchRepository
                .findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                        employee.getId(),
                        range.startDate(),
                        range.endDate()
                );
    }

    /**
     * Retrieves chronological attendance punches for any employee identified by {@code employeeId}
     * for HR inspection, supporting optional date-range and {@link PunchType} filters.
     */
    @Transactional(readOnly = true)
    public HrAttendanceHistory getEmployeePunchHistoryForHr(
            String employeeId,
            LocalDate fromDate,
            LocalDate toDate,
            PunchType punchType) {
        String normalizedEmployeeId = requireEmployeeId(employeeId);
        DateRange range = resolveHistoryDateRange(fromDate, toDate);
        Employee employee = resolveEmployeeByEmployeeId(normalizedEmployeeId);
        List<AttendancePunch> punches = attendancePunchRepository.findEmployeePunchesInDateRange(
                employee.getId(),
                range.startDate(),
                range.endDate(),
                punchType
        );
        return new HrAttendanceHistory(employee, range.startDate(), range.endDate(), punches);
    }

    /**
     * Generates a paginated, chronologically ordered HR attendance report with verifiable summary
     * metrics across all matching punch records.
     */
    @Transactional(readOnly = true)
    public HrAttendanceReportResponse generateAttendanceReport(
            LocalDate fromDate,
            LocalDate toDate,
            String employeeId,
            String department,
            PunchType punchType,
            PunchTimingStatus timingStatus,
            int page,
            int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be zero or positive.");
        }
        if (size < 1 || size > MAX_REPORT_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_REPORT_PAGE_SIZE + ".");
        }

        DateRange range = resolveDateRange(fromDate, toDate);
        String normalizedEmployeeId = normalizeOptionalEmployeeId(employeeId);
        String normalizedDepartment = normalizeOptionalDepartment(department);
        String departmentLower = normalizedDepartment != null
                ? normalizedDepartment.toLowerCase(Locale.ROOT)
                : null;

        Pageable pageable = PageRequest.of(page, size);
        Slice<AttendanceReportRow> reportSlice = attendancePunchRepository.findReportRows(
                range.startDate(),
                range.endDate(),
                normalizedEmployeeId,
                departmentLower,
                punchType,
                timingStatus,
                pageable
        );

        long distinctEmployees = attendancePunchRepository.countDistinctEmployeesForReport(
                range.startDate(),
                range.endDate(),
                normalizedEmployeeId,
                departmentLower,
                punchType,
                timingStatus
        );
        DailyPunchAggregate.AggregatedPunchCounts punchCounts = DailyPunchAggregate.summarize(
                attendancePunchRepository.summarizeReportPunches(
                        range.startDate(),
                        range.endDate(),
                        normalizedEmployeeId,
                        departmentLower,
                        punchType,
                        timingStatus
                )
        );
        Page<AttendanceReportRow> reportPage = new PageImpl<>(
                reportSlice.getContent(),
                pageable,
                punchCounts.totalPunches()
        );

        HrAttendanceReportResponse.ReportFilters filters = new HrAttendanceReportResponse.ReportFilters(
                normalizedEmployeeId,
                normalizedDepartment,
                punchType,
                timingStatus
        );

        return HrAttendanceReportResponse.from(
                range.startDate(),
                range.endDate(),
                filters,
                distinctEmployees,
                punchCounts,
                reportPage
        );
    }

    private static String normalizeOptionalEmployeeId(String employeeId) {
        if (employeeId == null || employeeId.isEmpty()) {
            return null;
        }
        String trimmed = employeeId.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_EMPLOYEE_ID_LENGTH
                || !EMPLOYEE_ID_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Employee ID filter is invalid.");
        }
        return trimmed;
    }

    private static String normalizeOptionalDepartment(String department) {
        if (department == null || department.isEmpty()) {
            return null;
        }
        String trimmed = department.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_DEPARTMENT_LENGTH) {
            throw new IllegalArgumentException("Department filter is invalid.");
        }
        return trimmed;
    }

    private DateRange resolveHistoryDateRange(LocalDate startDate, LocalDate endDate) {
        DateRange range = resolveDateRange(startDate, endDate);
        long inclusiveDays = ChronoUnit.DAYS.between(range.startDate(), range.endDate()) + 1L;
        if (inclusiveDays > MAX_HISTORY_RANGE_DAYS) {
            throw new InvalidDateRangeException(MAX_HISTORY_RANGE_EXCEEDED_MESSAGE);
        }
        return range;
    }

    private DateRange resolveDateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate effectiveEndDate = endDate != null ? endDate : LocalDate.now(attendanceClock);
        LocalDate effectiveStartDate = startDate != null
                ? startDate
                : effectiveEndDate.minusDays(DEFAULT_HISTORY_LOOKBACK_DAYS);

        if (effectiveStartDate.isAfter(effectiveEndDate)) {
            throw new IllegalArgumentException("Start date must not be after end date.");
        }
        return new DateRange(effectiveStartDate, effectiveEndDate);
    }

    private record DateRange(LocalDate startDate, LocalDate endDate) {
    }

    /**
     * Immutable result carrying resolved employee metadata, effective IST date bounds,
     * and chronological punches for HR attendance inspection.
     */
    public record HrAttendanceHistory(
            Employee employee,
            LocalDate fromDate,
            LocalDate toDate,
            List<AttendancePunch> punches
    ) {
        public HrAttendanceHistory {
            Objects.requireNonNull(employee, "Employee must not be null.");
            Objects.requireNonNull(fromDate, "From date must not be null.");
            Objects.requireNonNull(toDate, "To date must not be null.");
            punches = punches == null ? List.of() : List.copyOf(punches);
        }
    }

    /**
     * Retrieves the photo bytes and validated MIME content type for a punch owned by
     * the authenticated employee identified by {@code employeeId}.
     */
    @Transactional(readOnly = true)
    public PunchPhotoPayload getEmployeePunchPhoto(String employeeId, Long punchId) {
        String normalizedEmployeeId = requireEmployeeId(employeeId);
        if (punchId == null || punchId <= 0L) {
            throw new IllegalArgumentException("Punch ID must be a positive number.");
        }

        Employee employee = resolveEmployeeByEmployeeId(normalizedEmployeeId);
        AttendancePunch punch = attendancePunchRepository.findByIdAndEmployee_Id(punchId, employee.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Attendance punch not found"));

        String contentType = validateStoredPhotoContentType(punch.getPhotoContentType());
        byte[] photoBytes = punchPhotoStorageService.read(punch.getPhotoStorageKey());
        return new PunchPhotoPayload(photoBytes, contentType);
    }

    private static String validateStoredPhotoContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            throw new IllegalStateException("Stored photo content type is invalid.");
        }
        String normalized = contentType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_PHOTO_CONTENT_TYPES.contains(normalized)) {
            throw new IllegalStateException("Stored photo content type is unsupported.");
        }
        return normalized;
    }

    private Employee resolveEmployeeByEmployeeId(String normalizedEmployeeId) {
        return employeeRepository.findByEmployeeId(normalizedEmployeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
    }

    private static String requireEmployeeId(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Employee ID must not be blank.");
        }
        return employeeId.trim();
    }

    private static boolean isAttendanceUniqueConstraintViolation(DataIntegrityViolationException ex) {
        Throwable current = ex;
        int depth = 0;
        while (current != null && depth < MAX_EXCEPTION_CAUSE_DEPTH) {
            if (current instanceof ConstraintViolationException cve
                    && matchesAttendanceUniqueConstraint(cve.getConstraintName())) {
                return true;
            }
            current = current.getCause();
            depth++; 
        }
        return false;  
    }

    private static boolean matchesAttendanceUniqueConstraint(String constraintName) {
        if (constraintName == null || constraintName.isBlank()) {
            return false;
        }
        String normalized = constraintName
                .replace("\"", "")
                .replace("`", "")
                .trim()
                .toLowerCase(Locale.ROOT);
        return ATTENDANCE_UNIQUE_CONSTRAINT_PATTERN.matcher(normalized).matches();
    }

    private void deletePhotoBestEffort(String photoStorageKey) {
        try {
            punchPhotoStorageService.delete(photoStorageKey);
        } catch (RuntimeException ignored) {
            // Preserve the database/persistence exception without leaking storage cleanup failures.
        }
    }

    private static String validateInputs(
            String employeeId,
            PunchType punchType,
            MultipartFile photo,
            Double latitude,
            Double longitude) {
        String normalizedEmployeeId = requireEmployeeId(employeeId);
        if (punchType == null) {
            throw new IllegalArgumentException("Punch type must not be null.");
        }
        if (photo == null || photo.isEmpty()) {
            throw new IllegalArgumentException("Photo file is required.");
        }
        validateCoordinate("Latitude", latitude, MIN_LATITUDE, MAX_LATITUDE);
        validateCoordinate("Longitude", longitude, MIN_LONGITUDE, MAX_LONGITUDE);
        return normalizedEmployeeId;
    }

    private static void validateCoordinate(String name, Double value, double min, double max) {
        if (value == null || !Double.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be a finite number.");
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException(name + " must be between " + min + " and " + max + ".");
        }
    }

    /**
     * Immutable photo payload containing defensively copied image bytes and validated content type.
     */
    public record PunchPhotoPayload(byte[] bytes, String contentType) {

        public PunchPhotoPayload {
            Objects.requireNonNull(bytes, "Photo bytes must not be null.");
            if (bytes.length == 0) {
                throw new IllegalArgumentException("Photo bytes must not be empty.");
            }
            if (contentType == null || contentType.isBlank()) {
                throw new IllegalArgumentException("Photo content type must not be blank.");
            }
            bytes = Arrays.copyOf(bytes, bytes.length);
            contentType = contentType.trim().toLowerCase(Locale.ROOT);
        }

        @Override
        public byte[] bytes() {
            return Arrays.copyOf(bytes, bytes.length);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof PunchPhotoPayload other)) {
                return false;
            }
            return Arrays.equals(bytes, other.bytes) && Objects.equals(contentType, other.contentType);
        }

        @Override
        public int hashCode() {
            return Objects.hash(Arrays.hashCode(bytes), contentType);
        }

        @Override
        public String toString() {
            return "PunchPhotoPayload[bytesLength=" + bytes.length + ", contentType=" + contentType + "]";
        }
    }
}
