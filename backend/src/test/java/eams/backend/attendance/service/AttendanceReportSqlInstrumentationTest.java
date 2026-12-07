package eams.backend.attendance.service;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.repository.AttendancePunchRepository;
import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;
import eams.backend.employee.repository.EmployeeRepository;
import eams.backend.hr.dto.HrAttendanceReportResponse;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
                + "eams.backend.attendance.service.AttendanceReportSqlInstrumentationTest$RecordingStatementInspector"
})
class AttendanceReportSqlInstrumentationTest {

    @Autowired
    private AttendancePunchService attendancePunchService;

    @Autowired
    private AttendancePunchRepository attendancePunchRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    private LocalDate d1;
    private LocalDate d3;

    @BeforeEach
    void setUp() {
        attendancePunchRepository.deleteAll();
        employeeRepository.deleteAll();

        Employee empA = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-SQL-A")
                .employeeName("Alice SQL")
                .email("sql.a@example.test")
                .phoneNumber("9876543210")
                .department("Engineering")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        Employee empB = employeeRepository.saveAndFlush(Employee.builder()
                .employeeId("EMP-SQL-B")
                .employeeName("Bob SQL")
                .email("sql.b@example.test")
                .phoneNumber("9876543211")
                .department("Finance")
                .password("$2a$10$dummybcryptpasswordhashvaluefortestonly000000000000")
                .role(Role.EMPLOYEE)
                .enabled(true)
                .build());

        d1 = LocalDate.of(2026, 12, 1);
        LocalDate d2 = LocalDate.of(2026, 12, 2);
        d3 = LocalDate.of(2026, 12, 3);

        attendancePunchRepository.saveAndFlush(punch(empA, d1, PunchType.MORNING, "2026-12-01T04:28:00Z", PunchTimingStatus.EARLY, 2));
        attendancePunchRepository.saveAndFlush(punch(empB, d1, PunchType.MORNING, "2026-12-01T04:30:00Z", PunchTimingStatus.ON_TIME, 0));
        attendancePunchRepository.saveAndFlush(punch(empA, d1, PunchType.LUNCH, "2026-12-01T08:02:00Z", PunchTimingStatus.LATE, 2));
        attendancePunchRepository.saveAndFlush(punch(empB, d2, PunchType.MORNING, "2026-12-02T04:35:00Z", PunchTimingStatus.LATE, 5));
        attendancePunchRepository.saveAndFlush(punch(empA, d3, PunchType.EVENING, "2026-12-03T13:30:00Z", PunchTimingStatus.ON_TIME, 0));

        RecordingStatementInspector.clear();
    }

    @AfterEach
    void tearDown() {
        RecordingStatementInspector.clear();
        attendancePunchRepository.deleteAll();
        employeeRepository.deleteAll();
    }

    @Test
    void shouldExecuteExactlyThreeSqlQueriesWithNoStandalonePaginationCountQuery() {
        // 1. First page (page=0, size=2 of 5)
        RecordingStatementInspector.clear();
        HrAttendanceReportResponse page0 = attendancePunchService.generateAttendanceReport(
                d1, d3, null, null, null, null, 0, 2);
        List<String> page0Sql = RecordingStatementInspector.capturedSql();

        assertThreeReportQueriesWithoutPageCount(page0Sql);
        assertThat(page0.page()).isZero();
        assertThat(page0.size()).isEqualTo(2);
        assertThat(page0.totalElements()).isEqualTo(5L);
        assertThat(page0.totalPages()).isEqualTo(3);
        assertThat(page0.hasNext()).isTrue();
        assertThat(page0.hasPrevious()).isFalse();
        assertThat(page0.records()).hasSize(2);
        assertThat(page0.summary().totalPunchRecords()).isEqualTo(5L);
        assertThat(page0.summary().distinctEmployeesWithAttendance()).isEqualTo(2L);

        // 2. Middle page (page=1, size=2 of 5)
        RecordingStatementInspector.clear();
        HrAttendanceReportResponse page1 = attendancePunchService.generateAttendanceReport(
                d1, d3, null, null, null, null, 1, 2);
        List<String> page1Sql = RecordingStatementInspector.capturedSql();

        assertThreeReportQueriesWithoutPageCount(page1Sql);
        assertThat(page1.page()).isEqualTo(1);
        assertThat(page1.totalElements()).isEqualTo(5L);
        assertThat(page1.totalPages()).isEqualTo(3);
        assertThat(page1.hasNext()).isTrue();
        assertThat(page1.hasPrevious()).isTrue();
        assertThat(page1.records()).hasSize(2);

        // 3. Last page (page=2, size=2 of 5)
        RecordingStatementInspector.clear();
        HrAttendanceReportResponse page2 = attendancePunchService.generateAttendanceReport(
                d1, d3, null, null, null, null, 2, 2);
        List<String> page2Sql = RecordingStatementInspector.capturedSql();

        assertThreeReportQueriesWithoutPageCount(page2Sql);
        assertThat(page2.page()).isEqualTo(2);
        assertThat(page2.totalElements()).isEqualTo(5L);
        assertThat(page2.totalPages()).isEqualTo(3);
        assertThat(page2.hasNext()).isFalse();
        assertThat(page2.hasPrevious()).isTrue();
        assertThat(page2.records()).hasSize(1);

        // 4. Out-of-range page (page=5, size=2 of 5)
        RecordingStatementInspector.clear();
        HrAttendanceReportResponse outOfRange = attendancePunchService.generateAttendanceReport(
                d1, d3, null, null, null, null, 5, 2);
        List<String> outOfRangeSql = RecordingStatementInspector.capturedSql();

        assertThreeReportQueriesWithoutPageCount(outOfRangeSql);
        assertThat(outOfRange.page()).isEqualTo(5);
        assertThat(outOfRange.totalElements()).isEqualTo(5L);
        assertThat(outOfRange.totalPages()).isEqualTo(3);
        assertThat(outOfRange.hasNext()).isFalse();
        assertThat(outOfRange.hasPrevious()).isTrue();
        assertThat(outOfRange.records()).isEmpty();

        // 5. Filtered query returning 0 records
        RecordingStatementInspector.clear();
        HrAttendanceReportResponse emptyFiltered = attendancePunchService.generateAttendanceReport(
                d1, d3, "EMP-NO-MATCH", null, null, null, 0, 20);
        List<String> emptySql = RecordingStatementInspector.capturedSql();

        assertThreeReportQueriesWithoutPageCount(emptySql);
        assertThat(emptyFiltered.totalElements()).isZero();
        assertThat(emptyFiltered.totalPages()).isZero();
        assertThat(emptyFiltered.hasNext()).isFalse();
        assertThat(emptyFiltered.hasPrevious()).isFalse();
        assertThat(emptyFiltered.records()).isEmpty();
        assertThat(emptyFiltered.summary().totalPunchRecords()).isZero();
        assertThat(emptyFiltered.summary().distinctEmployeesWithAttendance()).isZero();

        // 6. Filtered query (department="engineering", punchType=MORNING) executes 3 queries and aligns summary + totalElements
        RecordingStatementInspector.clear();
        HrAttendanceReportResponse filtered = attendancePunchService.generateAttendanceReport(
                d1, d3, null, "Engineering", PunchType.MORNING, null, 0, 10);
        List<String> filteredSql = RecordingStatementInspector.capturedSql();

        assertThreeReportQueriesWithoutPageCount(filteredSql);
        assertThat(filtered.totalElements()).isEqualTo(1L);
        assertThat(filtered.totalPages()).isEqualTo(1);
        assertThat(filtered.hasNext()).isFalse();
        assertThat(filtered.hasPrevious()).isFalse();
        assertThat(filtered.records()).hasSize(1);
        assertThat(filtered.records().get(0).employeeId()).isEqualTo("EMP-SQL-A");
        assertThat(filtered.summary().totalPunchRecords()).isEqualTo(1L);
        assertThat(filtered.summary().distinctEmployeesWithAttendance()).isEqualTo(1L);
    }

    private static void assertThreeReportQueriesWithoutPageCount(List<String> sqlStatements) {
        assertThat(sqlStatements).hasSize(3);

        List<String> normalized = sqlStatements.stream()
                .map(sql -> sql.toLowerCase(Locale.ROOT))
                .toList();

        // Query 1: Slice report rows query (has order by, no count() aggregation)
        assertThat(normalized.get(0))
                .contains("from attendance_punches")
                .contains("order by")
                .doesNotContain("count(");

        // Query 2: Distinct employee count query
        assertThat(normalized.get(1))
                .contains("count(distinct")
                .contains("from attendance_punches");

        // Query 3: Grouped summary query
        assertThat(normalized.get(2))
                .contains("count(")
                .contains("group by")
                .contains("from attendance_punches");
    }

    private static AttendancePunch punch(
            Employee employee,
            LocalDate date,
            PunchType type,
            String instantIso,
            PunchTimingStatus status,
            int minutes) {
        Instant punchedAt = Instant.parse(instantIso);
        return new AttendancePunch(
                employee,
                date,
                type,
                punchedAt,
                type.getScheduledTime(),
                status,
                minutes,
                12.9716,
                77.5946,
                UUID.randomUUID() + ".png",
                "image/png",
                punchedAt
        );
    }

    public static class RecordingStatementInspector implements StatementInspector {

        private static final CopyOnWriteArrayList<String> STATEMENTS = new CopyOnWriteArrayList<>();

        @Override
        public String inspect(String sql) {
            if (sql != null) {
                STATEMENTS.add(sql);
            }
            return sql;
        }

        static void clear() {
            STATEMENTS.clear();
        }

        static List<String> capturedSql() {
            return List.copyOf(STATEMENTS);
        }
    }
}
