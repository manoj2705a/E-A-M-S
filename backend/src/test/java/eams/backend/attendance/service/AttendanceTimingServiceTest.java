package eams.backend.attendance.service;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AttendanceTimingServiceTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalDate SAMPLE_IST_DATE = LocalDate.of(2026, 12, 3);

    @Test
    void shouldExposeConfiguredIstScheduledTimesForAllPunchTypes() {
        assertThat(PunchType.MORNING.getScheduledTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(PunchType.LUNCH.getScheduledTime()).isEqualTo(LocalTime.of(13, 30));
        assertThat(PunchType.LUNCH_END.getScheduledTime()).isEqualTo(LocalTime.of(14, 10));
        assertThat(PunchType.EVENING.getScheduledTime()).isEqualTo(LocalTime.of(19, 0));

        Instant instant = istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 0));
        AttendanceTimingService service = new AttendanceTimingService(Clock.fixed(instant, IST_ZONE));

        assertThat(service.evaluate(PunchType.MORNING).scheduledTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(service.evaluate(PunchType.LUNCH).scheduledTime()).isEqualTo(LocalTime.of(13, 30));
        assertThat(service.evaluate(PunchType.LUNCH_END).scheduledTime()).isEqualTo(LocalTime.of(14, 10));
        assertThat(service.evaluate(PunchType.EVENING).scheduledTime()).isEqualTo(LocalTime.of(19, 0));
    }

    @Test
    void shouldClassifyMorningBeforeScheduledTimeAsEarlyWithWholeMinuteFloor() {
        Instant oneSecondEarly = istInstant(SAMPLE_IST_DATE, LocalTime.of(9, 59, 59));
        Instant oneMinFiftyNineSecEarly = istInstant(SAMPLE_IST_DATE, LocalTime.of(9, 58, 1));
        Instant fifteenMinEarly = istInstant(SAMPLE_IST_DATE, LocalTime.of(9, 45, 0));

        AttendanceTimingService.PunchTimingResult oneSecResult =
                evaluateAt(oneSecondEarly, PunchType.MORNING);
        assertThat(oneSecResult.timingStatus()).isEqualTo(PunchTimingStatus.EARLY);
        assertThat(oneSecResult.minutesEarlyOrLate()).isZero();
        assertThat(oneSecResult.scheduledTime()).isEqualTo(LocalTime.of(10, 0));

        AttendanceTimingService.PunchTimingResult partialMinResult =
                evaluateAt(oneMinFiftyNineSecEarly, PunchType.MORNING);
        assertThat(partialMinResult.timingStatus()).isEqualTo(PunchTimingStatus.EARLY);
        assertThat(partialMinResult.minutesEarlyOrLate()).isEqualTo(1);

        AttendanceTimingService.PunchTimingResult exactMinResult =
                evaluateAt(fifteenMinEarly, PunchType.MORNING);
        assertThat(exactMinResult.timingStatus()).isEqualTo(PunchTimingStatus.EARLY);
        assertThat(exactMinResult.minutesEarlyOrLate()).isEqualTo(15);
    }

    @Test
    void shouldApplyFiveMinuteMorningGracePeriodInclusivelyThroughTenOhFive() {
        Instant exactlyTen = istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 0, 0));
        Instant tenFourFiftyNine = istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 4, 59));
        Instant exactlyTenFive = istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 5, 0));
        Instant oneNanoAfterGrace = istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 5, 0, 1));
        Instant oneSecondAfterGrace = istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 5, 1));
        Instant sevenMinFiftyNineSecLate = istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 7, 59));

        for (Instant onTimeInstant : new Instant[]{exactlyTen, tenFourFiftyNine, exactlyTenFive}) {
            AttendanceTimingService.PunchTimingResult result = evaluateAt(onTimeInstant, PunchType.MORNING);
            assertThat(result.punchedAt()).isEqualTo(onTimeInstant);
            assertThat(result.attendanceDate()).isEqualTo(SAMPLE_IST_DATE);
            assertThat(result.scheduledTime()).isEqualTo(LocalTime.of(10, 0));
            assertThat(result.timingStatus()).isEqualTo(PunchTimingStatus.ON_TIME);
            assertThat(result.minutesEarlyOrLate()).isZero();
        }

        AttendanceTimingService.PunchTimingResult nanoLate = evaluateAt(oneNanoAfterGrace, PunchType.MORNING);
        assertThat(nanoLate.timingStatus()).isEqualTo(PunchTimingStatus.LATE);
        assertThat(nanoLate.minutesEarlyOrLate()).isEqualTo(5);

        AttendanceTimingService.PunchTimingResult secLate = evaluateAt(oneSecondAfterGrace, PunchType.MORNING);
        assertThat(secLate.timingStatus()).isEqualTo(PunchTimingStatus.LATE);
        assertThat(secLate.minutesEarlyOrLate()).isEqualTo(5);

        AttendanceTimingService.PunchTimingResult partialLate = evaluateAt(sevenMinFiftyNineSecLate, PunchType.MORNING);
        assertThat(partialLate.timingStatus()).isEqualTo(PunchTimingStatus.LATE);
        assertThat(partialLate.minutesEarlyOrLate()).isEqualTo(7);
    }

    @ParameterizedTest
    @EnumSource(value = PunchType.class, names = {"LUNCH", "LUNCH_END", "EVENING"})
    void shouldApplyNoGracePeriodAndUseDurationMinuteFloorForNonMorningPunches(PunchType punchType) {
        LocalTime scheduled = punchType.getScheduledTime();

        Instant oneSecondEarly = istInstant(SAMPLE_IST_DATE, scheduled.minusSeconds(1));
        Instant twoMinFiftyNineEarly = istInstant(SAMPLE_IST_DATE, scheduled.minusMinutes(2).minusSeconds(59));
        Instant exact = istInstant(SAMPLE_IST_DATE, scheduled);
        Instant oneSecondLate = istInstant(SAMPLE_IST_DATE, scheduled.plusSeconds(1));
        Instant threeMinFortyFiveLate = istInstant(SAMPLE_IST_DATE, scheduled.plusMinutes(3).plusSeconds(45));

        AttendanceTimingService.PunchTimingResult earlyOneSec = evaluateAt(oneSecondEarly, punchType);
        assertThat(earlyOneSec.timingStatus()).isEqualTo(PunchTimingStatus.EARLY);
        assertThat(earlyOneSec.minutesEarlyOrLate()).isZero();
        assertThat(earlyOneSec.scheduledTime()).isEqualTo(scheduled);

        AttendanceTimingService.PunchTimingResult earlyFloor = evaluateAt(twoMinFiftyNineEarly, punchType);
        assertThat(earlyFloor.timingStatus()).isEqualTo(PunchTimingStatus.EARLY);
        assertThat(earlyFloor.minutesEarlyOrLate()).isEqualTo(2);

        AttendanceTimingService.PunchTimingResult onTime = evaluateAt(exact, punchType);
        assertThat(onTime.timingStatus()).isEqualTo(PunchTimingStatus.ON_TIME);
        assertThat(onTime.minutesEarlyOrLate()).isZero();

        AttendanceTimingService.PunchTimingResult lateOneSec = evaluateAt(oneSecondLate, punchType);
        assertThat(lateOneSec.timingStatus()).isEqualTo(PunchTimingStatus.LATE);
        assertThat(lateOneSec.minutesEarlyOrLate()).isZero();

        AttendanceTimingService.PunchTimingResult lateFloor = evaluateAt(threeMinFortyFiveLate, punchType);
        assertThat(lateFloor.timingStatus()).isEqualTo(PunchTimingStatus.LATE);
        assertThat(lateFloor.minutesEarlyOrLate()).isEqualTo(3);
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-03T18:29:59Z, 2026-12-03, EVENING, LATE, 299",
            "2026-12-03T18:30:00Z, 2026-12-04, MORNING, EARLY, 600",
            "2026-12-03T18:45:00Z, 2026-12-04, MORNING, EARLY, 585"
    })
    void shouldDeriveAttendanceDateAndLocalScheduleInAsiaKolkataAcrossUtcMidnightRollover(
            String utcInstantText,
            String expectedIstDateText,
            PunchType punchType,
            PunchTimingStatus expectedStatus,
            int expectedMinutes) {
        Instant serverInstant = Instant.parse(utcInstantText);
        // Inject a UTC-zoned clock to verify AttendanceTimingService always evaluates in Asia/Kolkata.
        AttendanceTimingService service = new AttendanceTimingService(Clock.fixed(serverInstant, ZoneOffset.UTC));

        AttendanceTimingService.PunchTimingResult result = service.evaluate(punchType);

        assertThat(result.punchedAt()).isEqualTo(serverInstant);
        assertThat(result.attendanceDate()).isEqualTo(LocalDate.parse(expectedIstDateText));
        assertThat(result.scheduledTime()).isEqualTo(punchType.getScheduledTime());
        assertThat(result.timingStatus()).isEqualTo(expectedStatus);
        assertThat(result.minutesEarlyOrLate()).isEqualTo(expectedMinutes);
    }

    @Test
    void shouldRejectNullClockAndNullPunchType() {
        assertThatThrownBy(() -> new AttendanceTimingService(null))
                .isInstanceOf(NullPointerException.class);

        AttendanceTimingService service = new AttendanceTimingService(
                Clock.fixed(istInstant(SAMPLE_IST_DATE, LocalTime.of(10, 0)), IST_ZONE)
        );
        assertThatThrownBy(() -> service.evaluate(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static AttendanceTimingService.PunchTimingResult evaluateAt(Instant instant, PunchType punchType) {
        AttendanceTimingService service = new AttendanceTimingService(Clock.fixed(instant, IST_ZONE));
        return service.evaluate(punchType);
    }

    private static Instant istInstant(LocalDate date, LocalTime time) {
        return ZonedDateTime.of(date, time, IST_ZONE).toInstant();
    }
}
