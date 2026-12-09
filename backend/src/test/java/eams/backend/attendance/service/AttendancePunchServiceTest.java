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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttendancePunchServiceTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");
    // 2026-12-03T18:45:00Z corresponds to 2026-12-04T00:15:00+05:30 in Asia/Kolkata.
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-03T18:45:00Z");
    private static final LocalDate EXPECTED_IST_DATE = LocalDate.of(2026, 12, 4);

    private static final Long EMPLOYEE_DB_ID = 42L;
    private static final String EMPLOYEE_BUSINESS_ID = "EMP-001";
    private static final Long OTHER_EMPLOYEE_DB_ID = 99L;

    @Mock
    private AttendancePunchRepository attendancePunchRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private AttendanceTimingService attendanceTimingService;

    @Mock
    private PunchPhotoStorageService punchPhotoStorageService;

    private Clock attendanceClock;
    private AttendancePunchService attendancePunchService;

    @BeforeEach
    void setUp() {
        attendanceClock = Clock.fixed(FIXED_INSTANT, IST_ZONE);
        attendancePunchService = new AttendancePunchService(
                attendancePunchRepository,
                employeeRepository,
                attendanceTimingService,
                punchPhotoStorageService,
                attendanceClock
        );
    }

    @Test
    void shouldRecordPunchUsingAuthenticatedEmployeeBusinessIdAndServerTiming() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        MockMultipartFile photo = samplePhotoFile();
        Instant serverPunchedAt = Instant.parse("2026-12-04T04:32:00Z");
        LocalDate istDate = LocalDate.of(2026, 12, 4);
        AttendanceTimingService.PunchTimingResult timingResult = new AttendanceTimingService.PunchTimingResult(
                serverPunchedAt,
                istDate,
                LocalTime.of(10, 0),
                PunchTimingStatus.ON_TIME,
                0
        );
        PunchPhotoStorageService.StoredPhoto storedPhoto =
                new PunchPhotoStorageService.StoredPhoto("123e4567-e89b-12d3-a456-426614174000.png", "image/png");

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendanceTimingService.evaluate(PunchType.MORNING)).thenReturn(timingResult);
        when(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                EMPLOYEE_DB_ID, istDate, PunchType.MORNING)).thenReturn(false);
        when(punchPhotoStorageService.store(photo)).thenReturn(storedPhoto);
        when(attendancePunchRepository.saveAndFlush(any(AttendancePunch.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AttendancePunch saved = attendancePunchService.recordPunch(
                "  " + EMPLOYEE_BUSINESS_ID + "  ",
                PunchType.MORNING,
                photo,
                12.9716,
                77.5946
        );

        ArgumentCaptor<AttendancePunch> punchCaptor = ArgumentCaptor.forClass(AttendancePunch.class);
        InOrder order = inOrder(
                employeeRepository,
                attendanceTimingService,
                attendancePunchRepository,
                punchPhotoStorageService
        );
        order.verify(employeeRepository).findByEmployeeId(EMPLOYEE_BUSINESS_ID);
        order.verify(attendanceTimingService).evaluate(PunchType.MORNING);
        order.verify(attendancePunchRepository)
                .existsByEmployee_IdAndAttendanceDateAndPunchType(EMPLOYEE_DB_ID, istDate, PunchType.MORNING);
        order.verify(punchPhotoStorageService).store(photo);
        order.verify(attendancePunchRepository).saveAndFlush(punchCaptor.capture());

        AttendancePunch captured = punchCaptor.getValue();
        assertThat(saved).isSameAs(captured);
        assertThat(captured.getEmployee()).isSameAs(employee);
        assertThat(captured.getEmployee().getId()).isEqualTo(EMPLOYEE_DB_ID);
        assertThat(captured.getPunchType()).isEqualTo(PunchType.MORNING);
        assertThat(captured.getAttendanceDate()).isEqualTo(istDate);
        assertThat(captured.getPunchedAt()).isEqualTo(serverPunchedAt);
        assertThat(captured.getScheduledTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(captured.getTimingStatus()).isEqualTo(PunchTimingStatus.ON_TIME);
        assertThat(captured.getMinutesEarlyOrLate()).isZero();
        assertThat(captured.getLatitude()).isEqualTo(12.9716);
        assertThat(captured.getLongitude()).isEqualTo(77.5946);
        assertThat(captured.getPhotoStorageKey()).isEqualTo(storedPhoto.photoStorageKey());
        assertThat(captured.getPhotoContentType()).isEqualTo(storedPhoto.photoContentType());
        assertThat(captured.getCreatedAt()).isEqualTo(FIXED_INSTANT);
    }

    @Test
    void shouldRejectPunchWhenEmployeeDoesNotExistWithoutStoringPhoto() {
        MockMultipartFile photo = samplePhotoFile();
        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendancePunchService.recordPunch(
                EMPLOYEE_BUSINESS_ID,
                PunchType.MORNING,
                photo,
                12.9716,
                77.5946
        ))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(employeeRepository).findByEmployeeId(EMPLOYEE_BUSINESS_ID);
        verifyNoInteractions(attendanceTimingService, punchPhotoStorageService, attendancePunchRepository);
    }

    @Test
    void shouldRejectDuplicatePunchBeforeCallingPhotoStorage() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        MockMultipartFile photo = samplePhotoFile();
        AttendanceTimingService.PunchTimingResult timingResult = sampleTimingResult(PunchType.LUNCH);

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendanceTimingService.evaluate(PunchType.LUNCH)).thenReturn(timingResult);
        when(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                EMPLOYEE_DB_ID, timingResult.attendanceDate(), PunchType.LUNCH)).thenReturn(true);

        assertThatThrownBy(() -> attendancePunchService.recordPunch(
                EMPLOYEE_BUSINESS_ID,
                PunchType.LUNCH,
                photo,
                12.9716,
                77.5946
        ))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Attendance punch already recorded for today.");

        verifyNoInteractions(punchPhotoStorageService);
        verify(attendancePunchRepository).existsByEmployee_IdAndAttendanceDateAndPunchType(
                EMPLOYEE_DB_ID, timingResult.attendanceDate(), PunchType.LUNCH);
        verifyNoMoreInteractions(attendancePunchRepository);
    }

    @Test
    void shouldTranslateUniqueConstraintViolationAndCleanUpStoredPhotoOnRaceCondition() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        MockMultipartFile photo = samplePhotoFile();
        AttendanceTimingService.PunchTimingResult timingResult = sampleTimingResult(PunchType.EVENING);
        String storageKey = "123e4567-e89b-12d3-a456-426614174001.png";
        PunchPhotoStorageService.StoredPhoto storedPhoto =
                new PunchPhotoStorageService.StoredPhoto(storageKey, "image/png");

        ConstraintViolationException uniqueConstraintException = new ConstraintViolationException(
                "Unique constraint violation",
                new SQLException("Duplicate entry"),
                "PUBLIC.UK_ATTENDANCE_PUNCHES_EMPLOYEE_DATE_TYPE INDEX_1"
        );
        DataIntegrityViolationException integrityException =
                new DataIntegrityViolationException("Duplicate punch race", uniqueConstraintException);

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendanceTimingService.evaluate(PunchType.EVENING)).thenReturn(timingResult);
        when(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                EMPLOYEE_DB_ID, timingResult.attendanceDate(), PunchType.EVENING)).thenReturn(false);
        when(punchPhotoStorageService.store(photo)).thenReturn(storedPhoto);
        when(attendancePunchRepository.saveAndFlush(any(AttendancePunch.class))).thenThrow(integrityException);

        assertThatThrownBy(() -> attendancePunchService.recordPunch(
                EMPLOYEE_BUSINESS_ID,
                PunchType.EVENING,
                photo,
                12.9716,
                77.5946
        ))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Attendance punch already recorded for today.");

        verify(punchPhotoStorageService).delete(storageKey);
    }

    @Test
    void shouldCleanUpStoredPhotoAndPreserveOriginalExceptionWhenNonUniqueIntegrityFailureOccurs() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        MockMultipartFile photo = samplePhotoFile();
        AttendanceTimingService.PunchTimingResult timingResult = sampleTimingResult(PunchType.LUNCH_END);
        String storageKey = "123e4567-e89b-12d3-a456-426614174002.png";
        PunchPhotoStorageService.StoredPhoto storedPhoto =
                new PunchPhotoStorageService.StoredPhoto(storageKey, "image/png");
        DataIntegrityViolationException otherFailure =
                new DataIntegrityViolationException("Foreign key violation");

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendanceTimingService.evaluate(PunchType.LUNCH_END)).thenReturn(timingResult);
        when(attendancePunchRepository.existsByEmployee_IdAndAttendanceDateAndPunchType(
                EMPLOYEE_DB_ID, timingResult.attendanceDate(), PunchType.LUNCH_END)).thenReturn(false);
        when(punchPhotoStorageService.store(photo)).thenReturn(storedPhoto);
        when(attendancePunchRepository.saveAndFlush(any(AttendancePunch.class))).thenThrow(otherFailure);
        doThrow(new IllegalStateException("Cleanup failed")).when(punchPhotoStorageService).delete(storageKey);

        assertThatThrownBy(() -> attendancePunchService.recordPunch(
                EMPLOYEE_BUSINESS_ID,
                PunchType.LUNCH_END,
                photo,
                12.9716,
                77.5946
        ))
                .isSameAs(otherFailure);

        verify(punchPhotoStorageService).delete(storageKey);
    }

    @Test
    void shouldRejectInvalidPunchInputsWithoutTouchingStorageOrRepositories() {
        MockMultipartFile validPhoto = samplePhotoFile();
        MockMultipartFile emptyPhoto = new MockMultipartFile("photo", "empty.png", "image/png", new byte[0]);

        for (String invalidEmployeeId : new String[]{null, "", "   "}) {
            assertThatThrownBy(() -> attendancePunchService.recordPunch(
                    invalidEmployeeId, PunchType.MORNING, validPhoto, 12.97, 77.59))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        assertThatThrownBy(() -> attendancePunchService.recordPunch(
                EMPLOYEE_BUSINESS_ID, null, validPhoto, 12.97, 77.59))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> attendancePunchService.recordPunch(
                EMPLOYEE_BUSINESS_ID, PunchType.MORNING, null, 12.97, 77.59))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.recordPunch(
                EMPLOYEE_BUSINESS_ID, PunchType.MORNING, emptyPhoto, 12.97, 77.59))
                .isInstanceOf(IllegalArgumentException.class);

        for (Double invalidLat : new Double[]{null, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -90.0001, 90.0001}) {
            assertThatThrownBy(() -> attendancePunchService.recordPunch(
                    EMPLOYEE_BUSINESS_ID, PunchType.MORNING, validPhoto, invalidLat, 77.59))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        for (Double invalidLon : new Double[]{null, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -180.0001, 180.0001}) {
            assertThatThrownBy(() -> attendancePunchService.recordPunch(
                    EMPLOYEE_BUSINESS_ID, PunchType.MORNING, validPhoto, 12.97, invalidLon))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        verifyNoInteractions(employeeRepository, attendanceTimingService, punchPhotoStorageService, attendancePunchRepository);
    }

    @Test
    void shouldUseIstClockAndTwentyNineDayLookbackWhenHistoryDatesAreOmitted() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        List<AttendancePunch> expectedPunches = List.of(samplePunch(employee, "image/png"));
        LocalDate expectedStartDate = EXPECTED_IST_DATE.minusDays(29L);

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                EMPLOYEE_DB_ID, expectedStartDate, EXPECTED_IST_DATE))
                .thenReturn(expectedPunches);

        List<AttendancePunch> result = attendancePunchService.getEmployeePunchHistory(
                "  " + EMPLOYEE_BUSINESS_ID + "  ",
                null,
                null
        );

        assertThat(result).containsExactlyElementsOf(expectedPunches);
        InOrder order = inOrder(employeeRepository, attendancePunchRepository);
        order.verify(employeeRepository).findByEmployeeId(EMPLOYEE_BUSINESS_ID);
        order.verify(attendancePunchRepository)
                .findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                        EMPLOYEE_DB_ID, expectedStartDate, EXPECTED_IST_DATE);
    }

    @Test
    void shouldResolveDefaultStartOrEndDateWhenOnlyOneHistoryDateIsProvided() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        LocalDate explicitStart = EXPECTED_IST_DATE.minusDays(10L);
        LocalDate explicitEnd = LocalDate.of(2026, 11, 20);
        LocalDate expectedDerivedStart = explicitEnd.minusDays(29L);

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                EMPLOYEE_DB_ID, explicitStart, EXPECTED_IST_DATE)).thenReturn(List.of());
        when(attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                EMPLOYEE_DB_ID, expectedDerivedStart, explicitEnd)).thenReturn(List.of());

        attendancePunchService.getEmployeePunchHistory(EMPLOYEE_BUSINESS_ID, explicitStart, null);
        attendancePunchService.getEmployeePunchHistory(EMPLOYEE_BUSINESS_ID, null, explicitEnd);

        verify(attendancePunchRepository)
                .findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                        EMPLOYEE_DB_ID, explicitStart, EXPECTED_IST_DATE);
        verify(attendancePunchRepository)
                .findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                        EMPLOYEE_DB_ID, expectedDerivedStart, explicitEnd);
    }

    @Test
    void shouldPassExplicitHistoryDateRangeAndScopeToResolvedEmployeeId() {
        Employee authenticatedEmployee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        LocalDate startDate = LocalDate.of(2026, 11, 1);
        LocalDate endDate = LocalDate.of(2026, 11, 30);

        List<AttendancePunch> ownerPunches = List.of(samplePunch(authenticatedEmployee, "image/png"));

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(authenticatedEmployee));
        when(attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                EMPLOYEE_DB_ID, startDate, endDate)).thenReturn(ownerPunches);

        List<AttendancePunch> result = attendancePunchService.getEmployeePunchHistory(
                EMPLOYEE_BUSINESS_ID, startDate, endDate);

        assertThat(result).containsExactlyElementsOf(ownerPunches);
        verify(employeeRepository).findByEmployeeId(EMPLOYEE_BUSINESS_ID);
        verify(attendancePunchRepository)
                .findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                        EMPLOYEE_DB_ID, startDate, endDate);
        verifyNoMoreInteractions(employeeRepository, attendancePunchRepository);
    }

    @Test
    void shouldResolveIdentityByBusinessIdRatherThanDatabaseIdOnHistoryLookup() {
        String foreignDatabaseIdAsInput = String.valueOf(OTHER_EMPLOYEE_DB_ID);
        when(employeeRepository.findByEmployeeId(foreignDatabaseIdAsInput)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistory(
                foreignDatabaseIdAsInput, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(employeeRepository).findByEmployeeId(foreignDatabaseIdAsInput);
        verifyNoInteractions(attendancePunchRepository);
    }

    @Test
    void shouldRejectInvertedHistoryDateRangeBeforeQueryingRepositories() {
        LocalDate startDate = LocalDate.of(2026, 12, 10);
        LocalDate endDate = LocalDate.of(2026, 12, 5);

        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistory(
                EMPLOYEE_BUSINESS_ID, startDate, endDate))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(employeeRepository, attendancePunchRepository, punchPhotoStorageService);
    }

    @Test
    void shouldRejectUnknownOrBlankEmployeeIdOnHistoryLookup() {
        for (String invalidId : new String[]{null, "", "   "}) {
            assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistory(invalidId, null, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(employeeRepository, attendancePunchRepository);

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistory(EMPLOYEE_BUSINESS_ID, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(attendancePunchRepository);
    }

    @Test
    void shouldRetrievePhotoForOwningEmployeeWithDefensiveByteArrayCopies() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        Long punchId = 55L;
        AttendancePunch punch = samplePunch(employee, "  IMAGE/PNG  ");
        byte[] storedBytes = new byte[]{1, 2, 3, 4, 5};

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendancePunchRepository.findByIdAndEmployee_Id(punchId, EMPLOYEE_DB_ID))
                .thenReturn(Optional.of(punch));
        when(punchPhotoStorageService.read(punch.getPhotoStorageKey())).thenReturn(storedBytes);

        AttendancePunchService.PunchPhotoPayload payload =
                attendancePunchService.getEmployeePunchPhoto("  " + EMPLOYEE_BUSINESS_ID + "  ", punchId);

        assertThat(payload.contentType()).isEqualTo("image/png");
        assertThat(payload.bytes()).containsExactly(1, 2, 3, 4, 5);

        // Mutate the original source array and the first returned copy to verify defensive copying.
        storedBytes[0] = 99;
        byte[] firstRead = payload.bytes();
        firstRead[1] = 88;
        assertThat(payload.bytes()).containsExactly(1, 2, 3, 4, 5);

        InOrder order = inOrder(employeeRepository, attendancePunchRepository, punchPhotoStorageService);
        order.verify(employeeRepository).findByEmployeeId(EMPLOYEE_BUSINESS_ID);
        order.verify(attendancePunchRepository).findByIdAndEmployee_Id(punchId, EMPLOYEE_DB_ID);
        order.verify(punchPhotoStorageService).read(punch.getPhotoStorageKey());
    }

    @Test
    void shouldReturnNotFoundWhenPunchDoesNotExistOrBelongsToDifferentEmployee() {
        Employee authenticatedEmployee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        Long foreignPunchId = 77L;

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(authenticatedEmployee));
        when(attendancePunchRepository.findByIdAndEmployee_Id(foreignPunchId, EMPLOYEE_DB_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchPhoto(EMPLOYEE_BUSINESS_ID, foreignPunchId))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(attendancePunchRepository).findByIdAndEmployee_Id(foreignPunchId, EMPLOYEE_DB_ID);
        verifyNoInteractions(punchPhotoStorageService);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -99L})
    void shouldRejectInvalidEmployeeAndPunchIdsOnPhotoRetrieval(long invalidPunchId) {
        for (String invalidEmployeeId : new String[]{null, "", "   "}) {
            assertThatThrownBy(() -> attendancePunchService.getEmployeePunchPhoto(invalidEmployeeId, 1L))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchPhoto(EMPLOYEE_BUSINESS_ID, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchPhoto(EMPLOYEE_BUSINESS_ID, invalidPunchId))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(employeeRepository, attendancePunchRepository, punchPhotoStorageService);
    }

    @Test 
    void shouldRejectUnsupportedOrBlankStoredContentTypeBeforeReadingPhotoBytes() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        Long punchId = 88L;
        AttendancePunch unsupportedTypePunch = samplePunch(employee, "image/gif");

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendancePunchRepository.findByIdAndEmployee_Id(punchId, EMPLOYEE_DB_ID))
                .thenReturn(Optional.of(unsupportedTypePunch));

        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchPhoto(EMPLOYEE_BUSINESS_ID, punchId))
                .isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(punchPhotoStorageService);
    }

    @Test
    void shouldReturnHrAttendanceHistoryWithDefaultDatesAndOptionalPunchTypeFilter() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        LocalDate expectedStart = EXPECTED_IST_DATE.minusDays(29L);
        AttendancePunch morning = samplePunch(employee, "image/png");

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendancePunchRepository.findEmployeePunchesInDateRange(
                EMPLOYEE_DB_ID, expectedStart, EXPECTED_IST_DATE, PunchType.MORNING))
                .thenReturn(List.of(morning));

        AttendancePunchService.HrAttendanceHistory history = attendancePunchService.getEmployeePunchHistoryForHr(
                "  " + EMPLOYEE_BUSINESS_ID + "  ", null, null, PunchType.MORNING);

        assertThat(history.employee()).isSameAs(employee);
        assertThat(history.fromDate()).isEqualTo(expectedStart);
        assertThat(history.toDate()).isEqualTo(EXPECTED_IST_DATE);
        assertThat(history.punches()).containsExactly(morning);
    }

    @Test
    void shouldRejectInvalidDateRangeAndMissingEmployeeOnHrAttendanceHistory() {
        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistoryForHr(
                EMPLOYEE_BUSINESS_ID, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 5), null))
                .isInstanceOf(IllegalArgumentException.class);

        when(employeeRepository.findByEmployeeId("EMP-MISSING")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistoryForHr(
                "EMP-MISSING", null, null, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Employee not found");
    }

    @Test
    void shouldGenerateAttendanceReportWithFiltersSummaryAndPagination() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 4);
        PageRequest pageable = PageRequest.of(0, 10);
        AttendanceReportRow row = new AttendanceReportRow(
                EMPLOYEE_BUSINESS_ID, "Test Employee", "Engineering",
                LocalDate.of(2026, 12, 2), PunchType.MORNING, FIXED_INSTANT,
                LocalTime.of(10, 0), PunchTimingStatus.LATE, 10);

        when(attendancePunchRepository.findReportRows(
                from, to, EMPLOYEE_BUSINESS_ID, "engineering", PunchType.MORNING, PunchTimingStatus.LATE, pageable))
                .thenReturn(new SliceImpl<>(List.of(row), pageable, false));
        when(attendancePunchRepository.countDistinctEmployeesForReport(
                from, to, EMPLOYEE_BUSINESS_ID, "engineering", PunchType.MORNING, PunchTimingStatus.LATE))
                .thenReturn(1L);
        when(attendancePunchRepository.summarizeReportPunches(
                from, to, EMPLOYEE_BUSINESS_ID, "engineering", PunchType.MORNING, PunchTimingStatus.LATE))
                .thenReturn(List.of(new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.LATE, 1L)));

        HrAttendanceReportResponse report = attendancePunchService.generateAttendanceReport(
                from, to, "  " + EMPLOYEE_BUSINESS_ID + " ", " Engineering ",
                PunchType.MORNING, PunchTimingStatus.LATE, 0, 10);

        assertThat(report.success()).isTrue();
        assertThat(report.fromDate()).isEqualTo(from);
        assertThat(report.toDate()).isEqualTo(to);
        assertThat(report.summary().totalPunchRecords()).isEqualTo(1L);
        assertThat(report.summary().distinctEmployeesWithAttendance()).isEqualTo(1L);
        assertThat(report.summary().punchesByType()).containsEntry(PunchType.MORNING, 1L).containsEntry(PunchType.EVENING, 0L);
        assertThat(report.summary().punchesByTimingStatus()).containsEntry(PunchTimingStatus.LATE, 1L).containsEntry(PunchTimingStatus.ON_TIME, 0L);
        assertThat(report.page()).isZero();
        assertThat(report.size()).isEqualTo(10);
        assertThat(report.totalElements()).isEqualTo(1L);
        assertThat(report.totalPages()).isEqualTo(1);
        assertThat(report.hasNext()).isFalse();
        assertThat(report.hasPrevious()).isFalse();
        assertThat(report.records()).containsExactly(row);
        assertThat(report.toString()).contains("[PROTECTED").doesNotContain("Test Employee");
    }

    @Test
    void shouldDerivePaginationMetadataFromGroupedSummaryAcrossFirstMiddleLastOutOfRangeAndEmptyPages() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 7);
        List<DailyPunchAggregate> multiBucketSummary = List.of(
                new DailyPunchAggregate(PunchType.MORNING, PunchTimingStatus.ON_TIME, 3L),
                new DailyPunchAggregate(PunchType.LUNCH, PunchTimingStatus.EARLY, 2L),
                new DailyPunchAggregate(PunchType.EVENING, PunchTimingStatus.LATE, 2L)
        ); // totalElements = 7

        AttendanceReportRow row1 = new AttendanceReportRow(
                "EMP-001", "Alice", "Engineering", LocalDate.of(2026, 12, 1),
                PunchType.MORNING, FIXED_INSTANT, LocalTime.of(10, 0), PunchTimingStatus.ON_TIME, 0);
        AttendanceReportRow row2 = new AttendanceReportRow(
                "EMP-002", "Bob", "Engineering", LocalDate.of(2026, 12, 1),
                PunchType.MORNING, FIXED_INSTANT, LocalTime.of(10, 0), PunchTimingStatus.ON_TIME, 0);
        AttendanceReportRow row3 = new AttendanceReportRow(
                "EMP-003", "Carol", "Engineering", LocalDate.of(2026, 12, 2),
                PunchType.LUNCH, FIXED_INSTANT, LocalTime.of(13, 30), PunchTimingStatus.EARLY, 2);

        when(attendancePunchRepository.countDistinctEmployeesForReport(from, to, null, null, null, null))
                .thenReturn(3L);
        when(attendancePunchRepository.summarizeReportPunches(from, to, null, null, null, null))
                .thenReturn(multiBucketSummary);

        // First page (page=0, size=3 of 7 -> totalPages=3)
        PageRequest p0 = PageRequest.of(0, 3);
        when(attendancePunchRepository.findReportRows(from, to, null, null, null, null, p0))
                .thenReturn(new SliceImpl<>(List.of(row1, row2, row3), p0, true));
        HrAttendanceReportResponse firstPage = attendancePunchService.generateAttendanceReport(
                from, to, null, null, null, null, 0, 3);
        assertThat(firstPage.page()).isZero();
        assertThat(firstPage.size()).isEqualTo(3);
        assertThat(firstPage.totalElements()).isEqualTo(7L);
        assertThat(firstPage.totalPages()).isEqualTo(3);
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(firstPage.hasPrevious()).isFalse();
        assertThat(firstPage.records()).hasSize(3);
        assertThat(firstPage.summary().totalPunchRecords()).isEqualTo(7L);

        // Middle page (page=1, size=3 of 7)
        PageRequest p1 = PageRequest.of(1, 3);
        when(attendancePunchRepository.findReportRows(from, to, null, null, null, null, p1))
                .thenReturn(new SliceImpl<>(List.of(row1, row2, row3), p1, true));
        HrAttendanceReportResponse middlePage = attendancePunchService.generateAttendanceReport(
                from, to, null, null, null, null, 1, 3);
        assertThat(middlePage.page()).isEqualTo(1);
        assertThat(middlePage.totalElements()).isEqualTo(7L);
        assertThat(middlePage.totalPages()).isEqualTo(3);
        assertThat(middlePage.hasNext()).isTrue();
        assertThat(middlePage.hasPrevious()).isTrue();

        // Last page (page=2, size=3 of 7 -> 1 row)
        PageRequest p2 = PageRequest.of(2, 3);
        when(attendancePunchRepository.findReportRows(from, to, null, null, null, null, p2))
                .thenReturn(new SliceImpl<>(List.of(row1), p2, false));
        HrAttendanceReportResponse lastPage = attendancePunchService.generateAttendanceReport(
                from, to, null, null, null, null, 2, 3);
        assertThat(lastPage.page()).isEqualTo(2);
        assertThat(lastPage.totalElements()).isEqualTo(7L);
        assertThat(lastPage.totalPages()).isEqualTo(3);
        assertThat(lastPage.hasNext()).isFalse();
        assertThat(lastPage.hasPrevious()).isTrue();
        assertThat(lastPage.records()).containsExactly(row1);
        assertThat(lastPage.summary().totalPunchRecords()).isEqualTo(7L);

        // Out-of-range page (page=5, size=3 of 7 -> empty content, totalElements=7, totalPages=3)
        PageRequest p5 = PageRequest.of(5, 3);
        when(attendancePunchRepository.findReportRows(from, to, null, null, null, null, p5))
                .thenReturn(new SliceImpl<>(List.of(), p5, false));
        HrAttendanceReportResponse outOfRange = attendancePunchService.generateAttendanceReport(
                from, to, null, null, null, null, 5, 3);
        assertThat(outOfRange.page()).isEqualTo(5);
        assertThat(outOfRange.size()).isEqualTo(3);
        assertThat(outOfRange.totalElements()).isEqualTo(7L);
        assertThat(outOfRange.totalPages()).isEqualTo(3);
        assertThat(outOfRange.hasNext()).isFalse();
        assertThat(outOfRange.hasPrevious()).isTrue();
        assertThat(outOfRange.records()).isEmpty();

        // Different page size (size=2 of 7 -> totalPages=4)
        PageRequest p0Size2 = PageRequest.of(0, 2);
        when(attendancePunchRepository.findReportRows(from, to, null, null, null, null, p0Size2))
                .thenReturn(new SliceImpl<>(List.of(row1, row2), p0Size2, true));
        HrAttendanceReportResponse size2Page = attendancePunchService.generateAttendanceReport(
                from, to, null, null, null, null, 0, 2);
        assertThat(size2Page.size()).isEqualTo(2);
        assertThat(size2Page.totalElements()).isEqualTo(7L);
        assertThat(size2Page.totalPages()).isEqualTo(4);
        assertThat(size2Page.hasNext()).isTrue();

        // Empty result set
        PageRequest emptyReq = PageRequest.of(0, 20);
        when(attendancePunchRepository.findReportRows(from, to, "EMP-NONE", null, null, null, emptyReq))
                .thenReturn(new SliceImpl<>(List.of(), emptyReq, false));
        when(attendancePunchRepository.countDistinctEmployeesForReport(from, to, "EMP-NONE", null, null, null))
                .thenReturn(0L);
        when(attendancePunchRepository.summarizeReportPunches(from, to, "EMP-NONE", null, null, null))
                .thenReturn(List.of());
        HrAttendanceReportResponse emptyPage = attendancePunchService.generateAttendanceReport(
                from, to, "EMP-NONE", null, null, null, 0, 20);
        assertThat(emptyPage.page()).isZero();
        assertThat(emptyPage.size()).isEqualTo(20);
        assertThat(emptyPage.totalElements()).isZero();
        assertThat(emptyPage.totalPages()).isZero();
        assertThat(emptyPage.hasNext()).isFalse();
        assertThat(emptyPage.hasPrevious()).isFalse();
        assertThat(emptyPage.records()).isEmpty();
        assertThat(emptyPage.summary().totalPunchRecords()).isZero();
    }

    @Test
    void shouldRejectInvalidReportParametersBeforeQueryingRepositories() {
        assertThatThrownBy(() -> attendancePunchService.generateAttendanceReport(
                null, null, null, null, null, null, -1, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.generateAttendanceReport(
                null, null, null, null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.generateAttendanceReport(
                null, null, null, null, null, null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.generateAttendanceReport(
                LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), null, null, null, null, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.generateAttendanceReport(
                null, null, "   ", null, null, null, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.generateAttendanceReport(
                null, null, "BAD ID!", null, null, null, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> attendancePunchService.generateAttendanceReport(
                null, null, null, "   ", null, null, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(attendancePunchRepository);
    }

    @Test
    void shouldAcceptUpTo365DaysAnd1DayAndReject366DaysForEmployeeAndHrHistory() {
        Employee employee = sampleEmployee(EMPLOYEE_DB_ID, EMPLOYEE_BUSINESS_ID);
        LocalDate start365 = LocalDate.of(2026, 1, 1);
        LocalDate end365 = LocalDate.of(2026, 12, 31);
        LocalDate end366 = LocalDate.of(2027, 1, 1);
        LocalDate singleDay = LocalDate.of(2026, 12, 4);

        when(employeeRepository.findByEmployeeId(EMPLOYEE_BUSINESS_ID)).thenReturn(Optional.of(employee));
        when(attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                EMPLOYEE_DB_ID, start365, end365)).thenReturn(List.of());
        when(attendancePunchRepository.findAllByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAscPunchedAtAsc(
                EMPLOYEE_DB_ID, singleDay, singleDay)).thenReturn(List.of());
        when(attendancePunchRepository.findEmployeePunchesInDateRange(
                EMPLOYEE_DB_ID, start365, end365, null)).thenReturn(List.of());
        when(attendancePunchRepository.findEmployeePunchesInDateRange(
                EMPLOYEE_DB_ID, singleDay, singleDay, null)).thenReturn(List.of());

        // 365 days & 1 day accepted for both employee and HR history
        assertThat(attendancePunchService.getEmployeePunchHistory(EMPLOYEE_BUSINESS_ID, start365, end365)).isEmpty();
        assertThat(attendancePunchService.getEmployeePunchHistory(EMPLOYEE_BUSINESS_ID, singleDay, singleDay)).isEmpty();
        assertThat(attendancePunchService.getEmployeePunchHistoryForHr(EMPLOYEE_BUSINESS_ID, start365, end365, null)
                .punches()).isEmpty();
        assertThat(attendancePunchService.getEmployeePunchHistoryForHr(EMPLOYEE_BUSINESS_ID, singleDay, singleDay, null)
                .punches()).isEmpty();

        // 366 days rejected before querying repository for both employee and HR history
        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistory(
                EMPLOYEE_BUSINESS_ID, start365, end366))
                .isInstanceOf(InvalidDateRangeException.class)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Attendance history date range cannot exceed 365 days.");

        assertThatThrownBy(() -> attendancePunchService.getEmployeePunchHistoryForHr(
                EMPLOYEE_BUSINESS_ID, start365, end366, null))
                .isInstanceOf(InvalidDateRangeException.class)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Attendance history date range cannot exceed 365 days.");

        // Report API remains unaffected by the 365-day history limit
        PageRequest pageable = PageRequest.of(0, 20);
        when(attendancePunchRepository.findReportRows(start365, end366, null, null, null, null, pageable))
                .thenReturn(new SliceImpl<>(List.of(), pageable, false));
        when(attendancePunchRepository.countDistinctEmployeesForReport(start365, end366, null, null, null, null))
                .thenReturn(0L);
        when(attendancePunchRepository.summarizeReportPunches(start365, end366, null, null, null, null))
                .thenReturn(List.of());

        HrAttendanceReportResponse report = attendancePunchService.generateAttendanceReport(
                start365, end366, null, null, null, null, 0, 20);
        assertThat(report.fromDate()).isEqualTo(start365);
        assertThat(report.toDate()).isEqualTo(end366);
    }

    private static Employee sampleEmployee(Long dbId, String businessId) {
        return Employee.builder()
                .id(dbId)
                .employeeId(businessId)
                .employeeName("Test Employee")
                .email(businessId.toLowerCase() + "@example.test")
                .phoneNumber("+15550100100")
                .department("Engineering")
                .password("$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000")
                .build();
    }

    private static MockMultipartFile samplePhotoFile() {
        return new MockMultipartFile(
                "photo",
                "punch.png",
                "image/png",
                "png-bytes".getBytes(StandardCharsets.UTF_8)
        );
    }

    private static AttendanceTimingService.PunchTimingResult sampleTimingResult(PunchType punchType) {
        return new AttendanceTimingService.PunchTimingResult(
                FIXED_INSTANT,
                EXPECTED_IST_DATE,
                punchType.getScheduledTime(),
                PunchTimingStatus.ON_TIME,
                0
        );
    }

    private static AttendancePunch samplePunch(Employee employee, String contentType) {
        return new AttendancePunch(
                employee,
                EXPECTED_IST_DATE,
                PunchType.MORNING,
                FIXED_INSTANT,
                LocalTime.of(10, 0),
                PunchTimingStatus.ON_TIME,
                0,
                12.9716,
                77.5946,
                "123e4567-e89b-12d3-a456-426614174999.png",
                contentType,
                FIXED_INSTANT
        );
    }
}
