package eams.backend.attendance.repository;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.repository.EmployeeRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class AttendancePunchRepositoryTest {

    @Autowired
    private AttendancePunchRepository attendancePunchRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldSaveAndRetrieveAttendancePunchWithAllPersistedFields() {
        Employee employee = persistEmployee("EMP-REPO-SAVE-01", "repo.save01@example.test");
        LocalDate attendanceDate = LocalDate.of(2026, 12, 3);
        Instant punchedAt = Instant.parse("2026-12-03T04:33:00Z");
        Instant createdAt = Instant.parse("2026-12-03T04:33:01Z");
        String storageKey = UUID.randomUUID() + ".png";

        AttendancePunch punch = new AttendancePunch(
                employee,
                attendanceDate,
                PunchType.MORNING,
                punchedAt,
                LocalTime.of(10, 0),
                PunchTimingStatus.ON_TIME,
                0,
                12.9716,
                77.5946,
                storageKey,
                "image/png",
                createdAt
        );

        AttendancePunch saved = attendancePunchRepository.saveAndFlush(punch);
        Long savedId = saved.getId();
        assertThat(savedId).isNotNull();

        entityManager.clear();

        Optional<AttendancePunch> reloadedOpt =
                attendancePunchRepository.findByIdAndEmployee_Id(savedId, employee.getId());
        assertThat(reloadedOpt).isPresent();

        AttendancePunch reloaded = reloadedOpt.get();
        assertThat(reloaded.getId()).isEqualTo(savedId);
        assertThat(reloaded.getEmployee().getId()).isEqualTo(employee.getId());
        assertThat(reloaded.getAttendanceDate()).isEqualTo(attendanceDate);
        assertThat(reloaded.getPunchType()).isEqualTo(PunchType.MORNING);
        assertThat(reloaded.getPunchedAt()).isEqualTo(punchedAt);
        assertThat(reloaded.getScheduledTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(reloaded.getTimingStatus()).isEqualTo(PunchTimingStatus.ON_TIME);
        assertThat(reloaded.getMinutesEarlyOrLate()).isZero();
        assertThat(reloaded.getLatitude()).isEqualTo(12.9716);
        assertThat(reloaded.getLongitude()).isEqualTo(77.5946);
        assertThat(reloaded.getPhotoStorageKey()).isEqualTo(storageKey);
        assertThat(reloaded.getPhotoContentType()).isEqualTo("image/png");
        assertThat(reloaded.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void shouldEnforceUniqueConstraintForSameEmployeeDateAndPunchType() {
        Employee employee = persistEmployee("EMP-REPO-UNIQ-01", "repo.uniq01@example.test");
        LocalDate date = LocalDate.of(2026, 12, 3);

        attendancePunchRepository.saveAndFlush(createPunch(
                employee,
                date,
                PunchType.MORNING,
                Instant.parse("2026-12-03T04:30:00Z"),
                PunchTimingStatus.ON_TIME,
                0
        ));

        AttendancePunch duplicate = createPunch(
                employee,
                date,
                PunchType.MORNING,
                Instant.parse("2026-12-03T04:34:00Z"),
                PunchTimingStatus.LATE,
                6
        );

        assertThatThrownBy(() -> attendancePunchRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> {
                    ConstraintViolationException cve = findConstraintViolation(ex);
                    assertThat(cve).isNotNull();
                    assertThat(cve.getConstraintName().toLowerCase(Locale.ROOT))
                            .contains("uk_attendance_punches_employee_date_type");
                });
    }

    @Test
    void shouldAllowDifferentPunchTypesOnSameDateDifferentDatesAndDifferentEmployees() {
        Employee employeeA = persistEmployee("EMP-REPO-ALLOW-A", "repo.allowa@example.test");
        Employee employeeB = persistEmployee("EMP-REPO-ALLOW-B", "repo.allowb@example.test");
        LocalDate dayOne = LocalDate.of(2026, 12, 3);
        LocalDate dayTwo = LocalDate.of(2026, 12, 4);

        AttendancePunch morningA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, dayOne, PunchType.MORNING,
                Instant.parse("2026-12-03T04:30:00Z"), PunchTimingStatus.EARLY, 1));
        AttendancePunch lunchA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, dayOne, PunchType.LUNCH,
                Instant.parse("2026-12-03T08:00:00Z"), PunchTimingStatus.ON_TIME, 0));
        AttendancePunch nextDayMorningA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, dayTwo, PunchType.MORNING,
                Instant.parse("2026-12-04T04:36:00Z"), PunchTimingStatus.LATE, 6));
        AttendancePunch morningB = attendancePunchRepository.saveAndFlush(createPunch(
                employeeB, dayOne, PunchType.MORNING,
                Instant.parse("2026-12-03T04:32:00Z"), PunchTimingStatus.ON_TIME, 0));

        assertThat(List.of(morningA.getId(), lunchA.getId(), nextDayMorningA.getId(), morningB.getId()))
                .doesNotContainNull()
                .doesNotHaveDuplicates();
    }

    @Test
    void shouldCheckPunchExistenceScopedByEmployeeDateAndType() {
        Employee employeeA = persistEmployee("EMP-REPO-EXISTS-A", "repo.existsa@example.test");
        Employee employeeB = persistEmployee("EMP-REPO-EXISTS-B", "repo.existsb@example.test");
        LocalDate targetDate = LocalDate.of(2026, 12, 3);

        attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, targetDate, PunchType.MORNING,
                Instant.parse("2026-12-03T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        entityManager.clear();

        assertThat(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                employeeA.getId(), targetDate, PunchType.MORNING)).isTrue();
        assertThat(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                employeeA.getId(), targetDate, PunchType.LUNCH)).isFalse();
        assertThat(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                employeeA.getId(), targetDate.plusDays(1), PunchType.MORNING)).isFalse();
        assertThat(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                employeeB.getId(), targetDate, PunchType.MORNING)).isFalse();
    }

    @Test
    void shouldFindPunchesByEmployeeAndDateOrderedByPunchedAtAsc() {
        Employee employeeA = persistEmployee("EMP-REPO-DAY-A", "repo.daya@example.test");
        Employee employeeB = persistEmployee("EMP-REPO-DAY-B", "repo.dayb@example.test");
        LocalDate targetDate = LocalDate.of(2026, 12, 3);
        LocalDate otherDate = LocalDate.of(2026, 12, 4);

        // Save out of chronological order along with another date and employee
        AttendancePunch eveningA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, targetDate, PunchType.EVENING,
                Instant.parse("2026-12-03T13:35:00Z"), PunchTimingStatus.LATE, 5));
        AttendancePunch morningA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, targetDate, PunchType.MORNING,
                Instant.parse("2026-12-03T04:28:00Z"), PunchTimingStatus.EARLY, 2));
        AttendancePunch lunchA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, targetDate, PunchType.LUNCH,
                Instant.parse("2026-12-03T08:00:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, otherDate, PunchType.MORNING,
                Instant.parse("2026-12-04T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                employeeB, targetDate, PunchType.MORNING,
                Instant.parse("2026-12-03T04:31:00Z"), PunchTimingStatus.ON_TIME, 0));

        entityManager.clear();

        List<AttendancePunch> results =
                attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateOrderByPunchedAtAsc(
                        employeeA.getId(), targetDate);

        assertThat(results)
                .extracting(AttendancePunch::getId)
                .containsExactly(morningA.getId(), lunchA.getId(), eveningA.getId());
    }

    @Test
    void shouldFindPunchesWithinInclusiveDateRangeOrderedByDateAndTimestampAsc() {
        Employee employeeA = persistEmployee("EMP-REPO-RANGE-A", "repo.rangea@example.test");
        Employee employeeB = persistEmployee("EMP-REPO-RANGE-B", "repo.rangeb@example.test");

        LocalDate rangeStart = LocalDate.of(2026, 12, 1);
        LocalDate rangeMid = LocalDate.of(2026, 12, 2);
        LocalDate rangeEnd = LocalDate.of(2026, 12, 5);

        // Out-of-range dates for employeeA
        attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, LocalDate.of(2026, 11, 30), PunchType.MORNING,
                Instant.parse("2026-11-30T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, LocalDate.of(2026, 12, 6), PunchType.MORNING,
                Instant.parse("2026-12-06T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));

        // In-range punches saved out of order
        AttendancePunch endLunchA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, rangeEnd, PunchType.LUNCH,
                Instant.parse("2026-12-05T08:01:00Z"), PunchTimingStatus.LATE, 1));
        AttendancePunch midEveningA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, rangeMid, PunchType.EVENING,
                Instant.parse("2026-12-02T13:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        AttendancePunch startMorningA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, rangeStart, PunchType.MORNING,
                Instant.parse("2026-12-01T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        AttendancePunch midMorningA = attendancePunchRepository.saveAndFlush(createPunch(
                employeeA, rangeMid, PunchType.MORNING,
                Instant.parse("2026-12-02T04:29:00Z"), PunchTimingStatus.EARLY, 1));

        // EmployeeB punch inside range should be excluded
        attendancePunchRepository.saveAndFlush(createPunch(
                employeeB, rangeMid, PunchType.MORNING,
                Instant.parse("2026-12-02T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));

        entityManager.clear();

        List<AttendancePunch> history =
                attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                        employeeA.getId(), rangeStart, rangeEnd);

        assertThat(history)
                .extracting(AttendancePunch::getId)
                .containsExactly(
                        startMorningA.getId(),
                        midMorningA.getId(),
                        midEveningA.getId(),
                        endLunchA.getId()
                );
    }

    @Test
    void shouldIsolateSinglePunchLookupByEmployeeIdWithoutAffectingOwnerRecord() {
        Employee owner = persistEmployee("EMP-REPO-ISO-A", "repo.isoa@example.test");
        Employee foreignEmployee = persistEmployee("EMP-REPO-ISO-B", "repo.isob@example.test");
        LocalDate date = LocalDate.of(2026, 12, 3);

        AttendancePunch ownerPunch = attendancePunchRepository.saveAndFlush(createPunch(
                owner, date, PunchType.MORNING,
                Instant.parse("2026-12-03T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        AttendancePunch foreignPunch = attendancePunchRepository.saveAndFlush(createPunch(
                foreignEmployee, date, PunchType.LUNCH,
                Instant.parse("2026-12-03T08:00:00Z"), PunchTimingStatus.ON_TIME, 0));

        entityManager.clear();

        assertThat(attendancePunchRepository.findByIdAndEmployee_Id(ownerPunch.getId(), foreignEmployee.getId()))
                .isEmpty();
        assertThat(attendancePunchRepository.findByIdAndEmployee_Id(ownerPunch.getId() + 10_000L, owner.getId()))
                .isEmpty();

        Optional<AttendancePunch> reloadedOwner =
                attendancePunchRepository.findByIdAndEmployee_Id(ownerPunch.getId(), owner.getId());
        Optional<AttendancePunch> reloadedForeign =
                attendancePunchRepository.findByIdAndEmployee_Id(foreignPunch.getId(), foreignEmployee.getId());

        assertThat(reloadedOwner).isPresent();
        assertThat(reloadedOwner.get().getPhotoStorageKey()).isEqualTo(ownerPunch.getPhotoStorageKey());
        assertThat(reloadedForeign).isPresent();
        assertThat(reloadedForeign.get().getPhotoStorageKey()).isEqualTo(foreignPunch.getPhotoStorageKey());
    }

    @Test
    void shouldAggregateDistinctEmployeesAndGroupedPunchCountsForTargetDateOnly() {
        LocalDate targetDate = LocalDate.of(2026, 12, 7);
        LocalDate previousDate = LocalDate.of(2026, 12, 6);

        assertThat(attendancePunchRepository.countDistinctEmployeesByAttendanceDate(targetDate)).isZero();
        assertThat(attendancePunchRepository.summarizePunchesByDate(targetDate)).isEmpty();

        Employee empA = persistEmployee("EMP-AGG-A", "agg.a@example.test");
        Employee empB = persistEmployee("EMP-AGG-B", "agg.b@example.test");

        attendancePunchRepository.saveAndFlush(createPunch(
                empA, targetDate, PunchType.MORNING,
                Instant.parse("2026-12-07T04:32:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                empA, targetDate, PunchType.LUNCH,
                Instant.parse("2026-12-07T08:05:00Z"), PunchTimingStatus.LATE, 5));
        attendancePunchRepository.saveAndFlush(createPunch(
                empB, targetDate, PunchType.MORNING,
                Instant.parse("2026-12-07T04:25:00Z"), PunchTimingStatus.EARLY, 5));
        // Previous day punch must not be counted for targetDate
        attendancePunchRepository.saveAndFlush(createPunch(
                empB, previousDate, PunchType.MORNING,
                Instant.parse("2026-12-06T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));

        entityManager.clear();

        assertThat(attendancePunchRepository.countDistinctEmployeesByAttendanceDate(targetDate)).isEqualTo(2L);
        List<DailyPunchAggregate> breakdown = attendancePunchRepository.summarizePunchesByDate(targetDate);
        assertThat(breakdown).containsExactlyInAnyOrder(
                new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.ON_TIME, 1L),
                new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.EARLY, 1L),
                new DailyPunchAggregate(PunchType.LUNCH, PunchTimingStatus.LATE, 1L)
        );
    }

    @Test
    void shouldFindEmployeePunchesInDateRangeOrderedChronologicallyWithOptionalPunchType() {
        Employee empA = persistEmployee("EMP-HR-ATT-A", "hr.atta@example.test");
        Employee empB = persistEmployee("EMP-HR-ATT-B", "hr.attb@example.test");

        LocalDate day1 = LocalDate.of(2026, 12, 1);
        LocalDate day2 = LocalDate.of(2026, 12, 2);
        LocalDate outOfRange = LocalDate.of(2026, 12, 10);

        AttendancePunch day2Evening = attendancePunchRepository.saveAndFlush(createPunch(
                empA, day2, PunchType.EVENING,
                Instant.parse("2026-12-02T13:32:00Z"), PunchTimingStatus.LATE, 2));
        AttendancePunch day1Morning = attendancePunchRepository.saveAndFlush(createPunch(
                empA, day1, PunchType.MORNING,
                Instant.parse("2026-12-01T04:28:00Z"), PunchTimingStatus.EARLY, 2));
        AttendancePunch day2Morning = attendancePunchRepository.saveAndFlush(createPunch(
                empA, day2, PunchType.MORNING,
                Instant.parse("2026-12-02T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                empA, outOfRange, PunchType.MORNING,
                Instant.parse("2026-12-10T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                empB, day1, PunchType.MORNING,
                Instant.parse("2026-12-01T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));

        entityManager.clear();

        List<AttendancePunch> allInRange = attendancePunchRepository.findEmployeePunchesInDateRange(
                empA.getId(), day1, day2, null);
        assertThat(allInRange)
                .extracting(AttendancePunch::getId)
                .containsExactly(day1Morning.getId(), day2Morning.getId(), day2Evening.getId());

        List<AttendancePunch> morningOnly = attendancePunchRepository.findEmployeePunchesInDateRange(
                empA.getId(), day1, day2, PunchType.MORNING);
        assertThat(morningOnly)
                .extracting(AttendancePunch::getId)
                .containsExactly(day1Morning.getId(), day2Morning.getId());
    }

    @Test
    void shouldQueryPaginatedChronologicalReportRowsAndAccurateAggregatesWithFilters() {
        Employee engEmp = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-RPT-01")
                .employeeName("Alice Eng")
                .email("rpt.alice@example.test")
                .phoneNumber("+15550100101")
                .department("Engineering")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .build());
        Employee finEmp = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-RPT-02")
                .employeeName("Bob Fin")
                .email("rpt.bob@example.test")
                .phoneNumber("+15550100102")
                .department("Finance")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .build());

        LocalDate day1 = LocalDate.of(2026, 12, 1);
        LocalDate day2 = LocalDate.of(2026, 12, 2);

        attendancePunchRepository.saveAndFlush(createPunch(
                engEmp, day2, PunchType.EVENING,
                Instant.parse("2026-12-02T13:35:00Z"), PunchTimingStatus.LATE, 5));
        attendancePunchRepository.saveAndFlush(createPunch(
                finEmp, day1, PunchType.MORNING,
                Instant.parse("2026-12-01T04:32:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                engEmp, day1, PunchType.MORNING,
                Instant.parse("2026-12-01T04:28:00Z"), PunchTimingStatus.EARLY, 2));

        entityManager.clear();

        Slice<AttendanceReportRow> page0 = attendancePunchRepository.findReportRows(
                day1, day2, null, null, null, null, PageRequest.of(0, 2));
        assertThat(page0.hasNext()).isTrue();
        assertThat(page0.hasPrevious()).isFalse();
        assertThat(page0.getContent())
                .extracting(AttendanceReportRow::employeeId)
                .containsExactly("EMP-RPT-01", "EMP-RPT-02");

        Slice<AttendanceReportRow> page1 = attendancePunchRepository.findReportRows(
                day1, day2, null, null, null, null, PageRequest.of(1, 2));
        assertThat(page1.hasNext()).isFalse();
        assertThat(page1.hasPrevious()).isTrue();
        assertThat(page1.getContent())
                .extracting(AttendanceReportRow::employeeId)
                .containsExactly("EMP-RPT-01");

        Slice<AttendanceReportRow> engMorning = attendancePunchRepository.findReportRows(
                day1, day2, null, "engineering", PunchType.MORNING, PunchTimingStatus.EARLY, PageRequest.of(0, 10));
        assertThat(engMorning.getContent()).hasSize(1);
        assertThat(engMorning.getContent().get(0).employeeId()).isEqualTo("EMP-RPT-01");

        assertThat(attendancePunchRepository.countDistinctEmployeesForReport(
                day1, day2, null, null, null, null)).isEqualTo(2L);
        assertThat(attendancePunchRepository.countDistinctEmployeesForReport(
                day1, day2, null, "engineering", null, null)).isEqualTo(1L);

        List<DailyPunchAggregate> summary = attendancePunchRepository.summarizeReportPunches(
                day1, day2, null, "engineering", null, null);
        assertThat(summary).containsExactlyInAnyOrder(
                new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.EARLY, 1L),
                new DailyPunchAggregate(PunchType.EVENING, PunchTimingStatus.LATE, 1L)
        );
    }

    @Test
    void shouldExecuteOnlySliceDataQueryWithoutSeparateCountQueryAcrossAllPagePositions() {
        Employee engEmp = persistEmployee("EMP-SLICE-01", "slice.01@example.test");
        LocalDate day1 = LocalDate.of(2026, 12, 1);
        LocalDate day2 = LocalDate.of(2026, 12, 2);
        LocalDate day3 = LocalDate.of(2026, 12, 3);

        attendancePunchRepository.saveAndFlush(createPunch(
                engEmp, day1, PunchType.MORNING, Instant.parse("2026-12-01T04:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                engEmp, day1, PunchType.LUNCH, Instant.parse("2026-12-01T08:00:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                engEmp, day2, PunchType.MORNING, Instant.parse("2026-12-02T04:35:00Z"), PunchTimingStatus.LATE, 5));
        attendancePunchRepository.saveAndFlush(createPunch(
                engEmp, day2, PunchType.EVENING, Instant.parse("2026-12-02T13:30:00Z"), PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(createPunch(
                engEmp, day3, PunchType.MORNING, Instant.parse("2026-12-03T04:28:00Z"), PunchTimingStatus.EARLY, 2));

        entityManager.clear();

        SessionFactory sessionFactory = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class);
        Statistics statistics = sessionFactory.getStatistics();
        boolean previouslyEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            // Page 0 (full page): Slice runs 1 SQL query (no countQuery)
            statistics.clear();
            Slice<AttendanceReportRow> firstPage = attendancePunchRepository.findReportRows(
                    day1, day3, null, null, null, null, PageRequest.of(0, 2));
            assertThat(firstPage.getContent()).hasSize(2);
            assertThat(firstPage.hasNext()).isTrue();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);

            // Middle page: 1 SQL query
            statistics.clear();
            Slice<AttendanceReportRow> middlePage = attendancePunchRepository.findReportRows(
                    day1, day3, null, null, null, null, PageRequest.of(1, 2));
            assertThat(middlePage.getContent()).hasSize(2);
            assertThat(middlePage.hasNext()).isTrue();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);

            // Last page: 1 SQL query
            statistics.clear();
            Slice<AttendanceReportRow> lastPage = attendancePunchRepository.findReportRows(
                    day1, day3, null, null, null, null, PageRequest.of(2, 2));
            assertThat(lastPage.getContent()).hasSize(1);
            assertThat(lastPage.hasNext()).isFalse();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);

            // Out-of-range page: 1 SQL query
            statistics.clear();
            Slice<AttendanceReportRow> outOfRangePage = attendancePunchRepository.findReportRows(
                    day1, day3, null, null, null, null, PageRequest.of(5, 2));
            assertThat(outOfRangePage.getContent()).isEmpty();
            assertThat(outOfRangePage.hasNext()).isFalse();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);

            // Full 3-query report flow (data slice + distinct employees + grouped summary)
            statistics.clear();
            attendancePunchRepository.findReportRows(day1, day3, null, null, null, null, PageRequest.of(0, 2));
            attendancePunchRepository.countDistinctEmployeesForReport(day1, day3, null, null, null, null);
            List<DailyPunchAggregate> grouped = attendancePunchRepository.summarizeReportPunches(
                    day1, day3, null, null, null, null);
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(3L);
            assertThat(DailyPunchAggregate.summarize(grouped).totalPunches()).isEqualTo(5L);
        } finally {
            statistics.clear();
            statistics.setStatisticsEnabled(previouslyEnabled);
        }
    }

    private Employee persistEmployee(String employeeId, String email) {
        return employeeRepository.saveAndFlush(Employee.builder()
                .employeeId(employeeId)
                .employeeName("Sample Employee")
                .email(email)
                .phoneNumber("+15550100009")
                .department("Engineering")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .build());
    }

    private static AttendancePunch createPunch(
            Employee employee,
            LocalDate attendanceDate,
            PunchType punchType,
            Instant punchedAt,
            PunchTimingStatus timingStatus,
            int minutesEarlyOrLate) {
        return new AttendancePunch(
                employee,
                attendanceDate,
                punchType,
                punchedAt,
                punchType.getScheduledTime(),
                timingStatus,
                minutesEarlyOrLate,
                12.9716,
                77.5946,
                UUID.randomUUID() + ".png",
                "image/png",
                punchedAt
        );
    }

    private static ConstraintViolationException findConstraintViolation(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof ConstraintViolationException cve) {
                return cve;
            }
            current = current.getCause();
        }
        return null;
    }
}
