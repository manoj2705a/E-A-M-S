package eams.backend.attendance.repository;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link AttendancePunch} persistence and parameterized lookups.
 */
public interface AttendancePunchRepository extends JpaRepository<AttendancePunch, Long> {

    /**
     * Checks whether a punch already exists for the specified employee primary key,
     * attendance business date, and punch type.
     */
    boolean existsByEmployee_IdAndAttendanceDateAndPunchType(
            Long employeeId,
            LocalDate attendanceDate,
            PunchType punchType
    );

    /**
     * Retrieves all punches recorded for one employee on a single attendance date,
     * ordered by punch timestamp ascending.
     */
    List<AttendancePunch> findAllByEmployee_IdAndAttendanceDateOrderByPunchedAtAsc(
            Long employeeId,
            LocalDate attendanceDate
    );

    /**
     * Retrieves all punches recorded for one employee within an inclusive attendance-date range,
     * ordered by attendance date ascending and then punch timestamp ascending.
     */
    List<AttendancePunch> findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
            Long employeeId,
            LocalDate startDate,
            LocalDate endDate
    );

    /**
     * Retrieves a single punch by its primary key only if it belongs to the specified
     * employee primary key.
     */
    Optional<AttendancePunch> findByIdAndEmployee_Id(Long id, Long employeeId);

    /**
     * Counts distinct employees who recorded at least one punch on the specified attendance date.
     */
    @Query("""
            SELECT COUNT(DISTINCT p.employee.id)
            FROM AttendancePunch p
            WHERE p.attendanceDate = :attendanceDate
            """)
    long countDistinctEmployeesByAttendanceDate(@Param("attendanceDate") LocalDate attendanceDate);

    /**
     * Aggregates punch counts grouped by {@link PunchType} and {@link PunchTimingStatus}
     * for the specified attendance date.
     */
    @Query("""
            SELECT new eams.backend.attendance.repository.DailyPunchAggregate(
                p.punchType,
                p.timingStatus,
                COUNT(p)
            )
            FROM AttendancePunch p
            WHERE p.attendanceDate = :attendanceDate
            GROUP BY p.punchType, p.timingStatus
            """)
    List<DailyPunchAggregate> summarizePunchesByDate(@Param("attendanceDate") LocalDate attendanceDate);

    /**
     * Retrieves chronological attendance punches for one employee within an inclusive
     * attendance-date range, optionally filtered by {@link PunchType}.
     */
    @Query("""
            SELECT p
            FROM AttendancePunch p
            WHERE p.employee.id = :employeeId
              AND p.attendanceDate BETWEEN :startDate AND :endDate
              AND (:punchType IS NULL OR p.punchType = :punchType)
            ORDER BY p.attendanceDate ASC, p.punchedAt ASC
            """)
    List<AttendancePunch> findEmployeePunchesInDateRange(
            @Param("employeeId") Long employeeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("punchType") PunchType punchType
    );

    /**
     * Retrieves a slice of chronologically ordered attendance report rows matching optional filters
     * without executing a separate total-row count query.
     */
    @Query("""
            SELECT new eams.backend.attendance.repository.AttendanceReportRow(
                e.employeeId,
                e.employeeName,
                e.department,
                p.attendanceDate,
                p.punchType,
                p.punchedAt,
                p.scheduledTime,
                p.timingStatus,
                p.minutesEarlyOrLate
            )
            FROM AttendancePunch p
            JOIN p.employee e
            WHERE p.attendanceDate BETWEEN :fromDate AND :toDate
              AND (:employeeId IS NULL OR e.employeeId = :employeeId)
              AND (:departmentLower IS NULL OR LOWER(e.department) = :departmentLower)
              AND (:punchType IS NULL OR p.punchType = :punchType)
              AND (:timingStatus IS NULL OR p.timingStatus = :timingStatus)
            ORDER BY p.attendanceDate ASC, p.punchedAt ASC, e.employeeId ASC
            """)
    Slice<AttendanceReportRow> findReportRows(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("employeeId") String employeeId,
            @Param("departmentLower") String departmentLower,
            @Param("punchType") PunchType punchType,
            @Param("timingStatus") PunchTimingStatus timingStatus,
            Pageable pageable
    );

    /**
     * Counts distinct employees matching the attendance report filter criteria.
     */
    @Query("""
            SELECT COUNT(DISTINCT e.id)
            FROM AttendancePunch p
            JOIN p.employee e
            WHERE p.attendanceDate BETWEEN :fromDate AND :toDate
              AND (:employeeId IS NULL OR e.employeeId = :employeeId)
              AND (:departmentLower IS NULL OR LOWER(e.department) = :departmentLower)
              AND (:punchType IS NULL OR p.punchType = :punchType)
              AND (:timingStatus IS NULL OR p.timingStatus = :timingStatus)
            """)
    long countDistinctEmployeesForReport(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("employeeId") String employeeId,
            @Param("departmentLower") String departmentLower,
            @Param("punchType") PunchType punchType,
            @Param("timingStatus") PunchTimingStatus timingStatus
    );

    /**
     * Aggregates matching report punch counts grouped by {@link PunchType} and {@link PunchTimingStatus}.
     */
    @Query("""
            SELECT new eams.backend.attendance.repository.DailyPunchAggregate(
                p.punchType,
                p.timingStatus,
                COUNT(p)
            )
            FROM AttendancePunch p
            JOIN p.employee e
            WHERE p.attendanceDate BETWEEN :fromDate AND :toDate
              AND (:employeeId IS NULL OR e.employeeId = :employeeId)
              AND (:departmentLower IS NULL OR LOWER(e.department) = :departmentLower)
              AND (:punchType IS NULL OR p.punchType = :punchType)
              AND (:timingStatus IS NULL OR p.timingStatus = :timingStatus)
            GROUP BY p.punchType, p.timingStatus
            """)
    List<DailyPunchAggregate> summarizeReportPunches(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("employeeId") String employeeId,
            @Param("departmentLower") String departmentLower,
            @Param("punchType") PunchType punchType,
            @Param("timingStatus") PunchTimingStatus timingStatus
    );
}
