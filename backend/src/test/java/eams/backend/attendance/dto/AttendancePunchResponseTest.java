package eams.backend.attendance.dto;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.employee.entity.Employee;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AttendancePunchResponseTest {

    private static final LocalDate SAMPLE_DATE = LocalDate.of(2026, 12, 3);
    private static final Instant SAMPLE_PUNCHED_AT = Instant.parse("2026-12-03T04:32:00Z");
    private static final Instant SAMPLE_CREATED_AT = Instant.parse("2026-12-03T04:32:01Z");
    private static final double SAMPLE_LATITUDE = 12.9716;
    private static final double SAMPLE_LONGITUDE = 77.5946;
    private static final String SAMPLE_STORAGE_KEY = "123e4567-e89b-12d3-a456-426614174000.png";
    private static final String SAMPLE_PHOTO_URL = "/api/attendance/punches/101/photo";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void shouldMapAllFieldsFromAttendancePunchEntityIncludingNonNullId() {
        Employee employee = sampleEmployee();
        AttendancePunch punch = new AttendancePunch(
                employee,
                SAMPLE_DATE,
                PunchType.MORNING,
                SAMPLE_PUNCHED_AT,
                LocalTime.of(10, 0),
                PunchTimingStatus.ON_TIME,
                0,
                SAMPLE_LATITUDE,
                SAMPLE_LONGITUDE,
                SAMPLE_STORAGE_KEY,
                "image/png",
                SAMPLE_CREATED_AT
        ) {
            @Override
            public Long getId() {
                return 101L;
            }
        };

        AttendancePunchResponse response = AttendancePunchResponse.from(punch, SAMPLE_PHOTO_URL);

        assertThat(response.id()).isEqualTo(101L);
        assertThat(response.attendanceDate()).isEqualTo(SAMPLE_DATE);
        assertThat(response.punchType()).isEqualTo(PunchType.MORNING);
        assertThat(response.punchedAt()).isEqualTo(SAMPLE_PUNCHED_AT);
        assertThat(response.scheduledTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(response.timingStatus()).isEqualTo(PunchTimingStatus.ON_TIME);
        assertThat(response.minutesEarlyOrLate()).isZero();
        assertThat(response.latitude()).isEqualTo(SAMPLE_LATITUDE);
        assertThat(response.longitude()).isEqualTo(SAMPLE_LONGITUDE);
        assertThat(response.photoUrl()).isEqualTo(SAMPLE_PHOTO_URL);
    }

    @Test
    void shouldMapIdDirectlyFromUnpersistedAttendancePunchConstructor() {
        AttendancePunch punch = createPunch(PunchType.LUNCH, PunchTimingStatus.ON_TIME, 0);

        AttendancePunchResponse response = AttendancePunchResponse.from(punch, "/api/attendance/punches/1/photo");

        assertThat(response.id()).isEqualTo(punch.getId());
    }

    @Test
    void shouldPreserveEarlyOnTimeAndLateStatusesAndExactMinutes() {
        AttendancePunch earlyPunch = createPunch(PunchType.MORNING, PunchTimingStatus.EARLY, 12);
        AttendancePunch onTimePunch = createPunch(PunchType.LUNCH, PunchTimingStatus.ON_TIME, 0);
        AttendancePunch latePunch = createPunch(PunchType.EVENING, PunchTimingStatus.LATE, 27);

        AttendancePunchResponse earlyResponse = AttendancePunchResponse.from(earlyPunch, "/api/attendance/punches/1/photo");
        AttendancePunchResponse onTimeResponse = AttendancePunchResponse.from(onTimePunch, "/api/attendance/punches/2/photo");
        AttendancePunchResponse lateResponse = AttendancePunchResponse.from(latePunch, "/api/attendance/punches/3/photo");

        assertThat(earlyResponse.timingStatus()).isEqualTo(PunchTimingStatus.EARLY);
        assertThat(earlyResponse.minutesEarlyOrLate()).isEqualTo(12);

        assertThat(onTimeResponse.timingStatus()).isEqualTo(PunchTimingStatus.ON_TIME);
        assertThat(onTimeResponse.minutesEarlyOrLate()).isZero();

        assertThat(lateResponse.timingStatus()).isEqualTo(PunchTimingStatus.LATE);
        assertThat(lateResponse.minutesEarlyOrLate()).isEqualTo(27);
    }

    @Test
    void shouldPassThroughSuppliedPhotoUrlUnchangedAndRejectNullEntity() {
        AttendancePunch punch = createPunch(PunchType.LUNCH_END, PunchTimingStatus.ON_TIME, 0);
        String customUrl = "/api/attendance/punches/555/photo";

        assertThat(AttendancePunchResponse.from(punch, customUrl).photoUrl()).isEqualTo(customUrl);
        assertThat(AttendancePunchResponse.from(punch, null).photoUrl()).isNull();

        assertThatThrownBy(() -> AttendancePunchResponse.from(null, customUrl))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Attendance punch must not be null.");
    }

    @Test
    void shouldStructurallyOmitSensitiveEntityFieldsAndRedactCoordinatesAndPhotoUrlInToString() {
        AttendancePunch punch = new AttendancePunch(
                sampleEmployee(),
                SAMPLE_DATE,
                PunchType.MORNING,
                SAMPLE_PUNCHED_AT,
                LocalTime.of(10, 0),
                PunchTimingStatus.ON_TIME,
                0,
                SAMPLE_LATITUDE,
                SAMPLE_LONGITUDE,
                SAMPLE_STORAGE_KEY,
                "image/png",
                SAMPLE_CREATED_AT
        ) {
            @Override
            public Long getId() {
                return 101L;
            }
        };

        AttendancePunchResponse response = AttendancePunchResponse.from(punch, SAMPLE_PHOTO_URL);

        List<String> componentNames = Arrays.stream(AttendancePunchResponse.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();
        assertThat(componentNames).containsExactly(
                "id",
                "attendanceDate",
                "punchType",
                "punchedAt",
                "scheduledTime",
                "timingStatus",
                "minutesEarlyOrLate",
                "latitude",
                "longitude",
                "photoUrl"
        );
        assertThat(componentNames).doesNotContain(
                "employee", "employeeId", "photoStorageKey", "photoContentType", "createdAt", "photoBytes"
        );

        String json = jsonMapper.writeValueAsString(response);
        JsonNode root = jsonMapper.readTree(json);
        assertThat(root.has("employee")).isFalse();
        assertThat(root.has("employeeId")).isFalse();
        assertThat(root.has("photoStorageKey")).isFalse();
        assertThat(root.has("photoContentType")).isFalse();
        assertThat(root.has("createdAt")).isFalse();
        assertThat(json).doesNotContain(SAMPLE_STORAGE_KEY, "EMP-DTO-001", "dto.user@example.test");

        String rendered = response.toString();
        assertThat(rendered).contains("[PROTECTED]");
        assertThat(rendered).doesNotContain(
                String.valueOf(SAMPLE_LATITUDE),
                String.valueOf(SAMPLE_LONGITUDE),
                SAMPLE_PHOTO_URL,
                SAMPLE_STORAGE_KEY,
                "EMP-DTO-001"
        );
    }

    private static AttendancePunch createPunch(PunchType punchType, PunchTimingStatus timingStatus, int minutes) {
        return new AttendancePunch(
                sampleEmployee(),
                SAMPLE_DATE,
                punchType,
                SAMPLE_PUNCHED_AT,
                punchType.getScheduledTime(),
                timingStatus,
                minutes,
                SAMPLE_LATITUDE,
                SAMPLE_LONGITUDE,
                SAMPLE_STORAGE_KEY,
                "image/png",
                SAMPLE_CREATED_AT
        );
    }

    private static Employee sampleEmployee() {
        return Employee.builder()
                .id(77L)
                .employeeId("EMP-DTO-001")
                .employeeName("Sample Employee")
                .email("dto.user@example.test")
                .phoneNumber("+15550100111")
                .department("Engineering")
                .password("$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000")
                .build();
    }
}
