package eams.backend.attendance.controller;

import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.service.AttendancePunchService;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.employee.entity.Employee;
import eams.backend.exception.GlobalExceptionHandler;
import eams.backend.exception.InvalidDateRangeException;
import eams.backend.exception.ResourceNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Isolated MVC slice tests for {@link AttendancePunchController} and {@link GlobalExceptionHandler}.
 * Security filters are disabled ({@code addFilters = false}); full JWT filter-chain behavior is verified
 * in {@code SecurityConfigTest}, while principal presence and identity isolation are exercised here via
 * {@code @AuthenticationPrincipal EmployeeUserDetails}.
 */
@WebMvcTest(controllers = AttendancePunchController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AttendancePunchControllerTest {

    private static final String PUNCHES_ENDPOINT = "/api/attendance/punches";
    private static final String PUNCH_PHOTO_ENDPOINT_TEMPLATE = "/api/attendance/punches/%s/photo";
    private static final String AUTHENTICATED_EMPLOYEE_ID = "EMP-AUTH-001";
    private static final String SPOOFED_EMPLOYEE_ID = "EMP-SPOOF-999";
    private static final String INTERNAL_STORAGE_KEY = "123e4567-e89b-12d3-a456-426614174000.png";
    private static final LocalDate SERVER_IST_DATE = LocalDate.of(2026, 12, 3);
    private static final Instant SERVER_PUNCHED_AT = Instant.parse("2026-12-03T04:32:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AttendancePunchService attendancePunchService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRecordPunchUsingAuthenticatedPrincipalAndIgnoreClientSpoofingParams() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);
        MockMultipartFile photo = samplePhotoFile();
        AttendancePunch savedPunch = samplePunch(101L, PunchType.MORNING, 12.9716, 77.5946);

        when(attendancePunchService.recordPunch(
                eq(AUTHENTICATED_EMPLOYEE_ID),
                eq(PunchType.MORNING),
                any(MultipartFile.class),
                eq(12.9716),
                eq(77.5946)
        )).thenReturn(savedPunch);

        MvcResult result = mockMvc.perform(multipart(PUNCHES_ENDPOINT)
                        .file(photo)
                        .param("punchType", "MORNING")
                        .param("latitude", "12.9716")
                        .param("longitude", "77.5946")
                        // Attempt to spoof protected server-derived fields
                        .param("employeeId", SPOOFED_EMPLOYEE_ID)
                        .param("id", "999")
                        .param("punchedAt", "2020-01-01T00:00:00Z")
                        .param("attendanceDate", "2020-01-01")
                        .param("timingStatus", "EARLY")
                        .param("minutesEarlyOrLate", "99")
                        .param("photoStorageKey", "../spoofed.png"))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(101))
                .andExpect(jsonPath("$.attendanceDate").value("2026-12-03"))
                .andExpect(jsonPath("$.punchType").value("MORNING"))
                .andExpect(jsonPath("$.punchedAt").value("2026-12-03T04:32:00Z"))
                .andExpect(jsonPath("$.scheduledTime").value("10:00:00"))
                .andExpect(jsonPath("$.timingStatus").value("ON_TIME"))
                .andExpect(jsonPath("$.minutesEarlyOrLate").value(0))
                .andExpect(jsonPath("$.latitude").value(12.9716))
                .andExpect(jsonPath("$.longitude").value(77.5946))
                .andExpect(jsonPath("$.photoUrl").value("/api/attendance/punches/101/photo"))
                .andExpect(jsonPath("$.employeeId").doesNotExist())
                .andExpect(jsonPath("$.employee").doesNotExist())
                .andExpect(jsonPath("$.photoStorageKey").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain(SPOOFED_EMPLOYEE_ID, INTERNAL_STORAGE_KEY, "2020-01-01", "spoofed.png");

        ArgumentCaptor<String> employeeIdCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<PunchType> punchTypeCaptor = ArgumentCaptor.forClass(PunchType.class);
        ArgumentCaptor<MultipartFile> photoCaptor = ArgumentCaptor.forClass(MultipartFile.class);
        ArgumentCaptor<Double> latCaptor = ArgumentCaptor.forClass(Double.class);
        ArgumentCaptor<Double> lonCaptor = ArgumentCaptor.forClass(Double.class);

        verify(attendancePunchService).recordPunch(
                employeeIdCaptor.capture(),
                punchTypeCaptor.capture(),
                photoCaptor.capture(),
                latCaptor.capture(),
                lonCaptor.capture()
        );

        assertThat(employeeIdCaptor.getValue()).isEqualTo(AUTHENTICATED_EMPLOYEE_ID);
        assertThat(punchTypeCaptor.getValue()).isEqualTo(PunchType.MORNING);
        assertThat(photoCaptor.getValue().getBytes()).isEqualTo(photo.getBytes());
        assertThat(latCaptor.getValue()).isEqualTo(12.9716);
        assertThat(lonCaptor.getValue()).isEqualTo(77.5946);
    }

    @Test
    void shouldRejectUnauthenticatedPostPunchWith401() throws Exception {
        mockMvc.perform(multipart(PUNCHES_ENDPOINT)
                        .file(samplePhotoFile())
                        .param("punchType", "MORNING")
                        .param("latitude", "12.9716")
                        .param("longitude", "77.5946"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(attendancePunchService);
    }

    @Test
    void shouldRejectInvalidPostPunchInputsWith400() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);

        // Missing photo
        mockMvc.perform(multipart(PUNCHES_ENDPOINT)
                        .param("punchType", "MORNING")
                        .param("latitude", "12.9716")
                        .param("longitude", "77.5946"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Missing punchType
        mockMvc.perform(multipart(PUNCHES_ENDPOINT)
                        .file(samplePhotoFile())
                        .param("latitude", "12.9716")
                        .param("longitude", "77.5946"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Out-of-range latitude
        mockMvc.perform(multipart(PUNCHES_ENDPOINT)
                        .file(samplePhotoFile())
                        .param("punchType", "MORNING")
                        .param("latitude", "91.0")
                        .param("longitude", "77.5946"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Out-of-range longitude
        mockMvc.perform(multipart(PUNCHES_ENDPOINT)
                        .file(samplePhotoFile())
                        .param("punchType", "MORNING")
                        .param("latitude", "12.9716")
                        .param("longitude", "-181.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Non-finite latitude
        mockMvc.perform(multipart(PUNCHES_ENDPOINT)
                        .file(samplePhotoFile())
                        .param("punchType", "MORNING")
                        .param("latitude", "NaN")
                        .param("longitude", "77.5946"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(attendancePunchService);
    }

    @Test
    void shouldReturnPunchHistoryWithExplicitDatesAndSafeDtoFields() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);
        LocalDate startDate = LocalDate.of(2026, 11, 1);
        LocalDate endDate = LocalDate.of(2026, 11, 30);

        List<AttendancePunch> punches = List.of(
                samplePunch(101L, PunchType.MORNING, 12.9716, 77.5946),
                samplePunch(102L, PunchType.LUNCH, 12.9718, 77.5949)
        );
        when(attendancePunchService.getEmployeePunchHistory(AUTHENTICATED_EMPLOYEE_ID, startDate, endDate))
                .thenReturn(punches);

        MvcResult result = mockMvc.perform(get(PUNCHES_ENDPOINT)
                        .queryParam("startDate", "2026-11-01")
                        .queryParam("endDate", "2026-11-30")
                        .queryParam("employeeId", SPOOFED_EMPLOYEE_ID))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(101))
                .andExpect(jsonPath("$[0].punchType").value("MORNING"))
                .andExpect(jsonPath("$[0].photoUrl").value("/api/attendance/punches/101/photo"))
                .andExpect(jsonPath("$[1].id").value(102))
                .andExpect(jsonPath("$[1].punchType").value("LUNCH"))
                .andExpect(jsonPath("$[1].photoUrl").value("/api/attendance/punches/102/photo"))
                .andExpect(jsonPath("$[0].employee").doesNotExist())
                .andExpect(jsonPath("$[0].employeeId").doesNotExist())
                .andExpect(jsonPath("$[0].photoStorageKey").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain(SPOOFED_EMPLOYEE_ID, INTERNAL_STORAGE_KEY);

        verify(attendancePunchService).getEmployeePunchHistory(AUTHENTICATED_EMPLOYEE_ID, startDate, endDate);
    }

    @Test
    void shouldPassNullDatesWhenOmittedOnGetPunchHistory() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);
        when(attendancePunchService.getEmployeePunchHistory(eq(AUTHENTICATED_EMPLOYEE_ID), isNull(), isNull()))
                .thenReturn(List.of());

        mockMvc.perform(get(PUNCHES_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(attendancePunchService).getEmployeePunchHistory(AUTHENTICATED_EMPLOYEE_ID, null, null);
    }

    @Test
    void shouldRejectMalformedHistoryDatesWith400AndUnauthenticatedWith401() throws Exception {
        mockMvc.perform(get(PUNCHES_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);

        mockMvc.perform(get(PUNCHES_ENDPOINT).queryParam("startDate", "2026/12/01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        mockMvc.perform(get(PUNCHES_ENDPOINT).queryParam("endDate", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        verifyNoInteractions(attendancePunchService);
    }

    @Test
    void shouldAccept365And1DayHistoryRangesAndReturn400WhenExceeding365Days() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);
        LocalDate start365 = LocalDate.of(2026, 1, 1);
        LocalDate end365 = LocalDate.of(2026, 12, 31);
        LocalDate end366 = LocalDate.of(2027, 1, 1);
        LocalDate singleDay = LocalDate.of(2026, 12, 3);

        when(attendancePunchService.getEmployeePunchHistory(AUTHENTICATED_EMPLOYEE_ID, start365, end365))
                .thenReturn(List.of(samplePunch(101L, PunchType.MORNING, 12.9716, 77.5946)));
        when(attendancePunchService.getEmployeePunchHistory(AUTHENTICATED_EMPLOYEE_ID, singleDay, singleDay))
                .thenReturn(List.of());
        when(attendancePunchService.getEmployeePunchHistory(AUTHENTICATED_EMPLOYEE_ID, start365, end366))
                .thenThrow(new InvalidDateRangeException("Attendance history date range cannot exceed 365 days."));

        mockMvc.perform(get(PUNCHES_ENDPOINT)
                        .queryParam("startDate", "2026-01-01")
                        .queryParam("endDate", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(101));

        mockMvc.perform(get(PUNCHES_ENDPOINT)
                        .queryParam("startDate", "2026-12-03")
                        .queryParam("endDate", "2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get(PUNCHES_ENDPOINT)
                        .queryParam("startDate", "2026-01-01")
                        .queryParam("endDate", "2027-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Attendance history date range cannot exceed 365 days."));
    }

    @Test
    void shouldReturnPhotoBytesAndSecurityHeadersForAuthenticatedOwner() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);
        byte[] photoBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

        when(attendancePunchService.getEmployeePunchPhoto(AUTHENTICATED_EMPLOYEE_ID, 101L))
                .thenReturn(new AttendancePunchService.PunchPhotoPayload(photoBytes, "image/png"));

        MvcResult result = mockMvc.perform(get(String.format(PUNCH_PHOTO_ENDPOINT_TEMPLATE, 101))
                        .queryParam("employeeId", SPOOFED_EMPLOYEE_ID))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(photoBytes))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"punch-photo.png\""))
                .andReturn();

        assertThat(result.getResponse().getHeaderNames())
                .doesNotContain("X-Photo-Storage-Key", "X-File-Path");
        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .doesNotContain(INTERNAL_STORAGE_KEY, "..");

        verify(attendancePunchService).getEmployeePunchPhoto(AUTHENTICATED_EMPLOYEE_ID, 101L);
    }

    @Test
    void shouldReturnSafeJpegContentDispositionFilenameWhenServingJpegPhoto() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

        when(attendancePunchService.getEmployeePunchPhoto(AUTHENTICATED_EMPLOYEE_ID, 102L))
                .thenReturn(new AttendancePunchService.PunchPhotoPayload(jpegBytes, "image/jpeg"));

        mockMvc.perform(get(String.format(PUNCH_PHOTO_ENDPOINT_TEMPLATE, 102)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(jpegBytes))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"punch-photo.jpg\""));
    }

    @Test
    void shouldRejectUnauthenticatedOrUnexpectedPrincipalPhotoRequestsWith401() throws Exception {
        mockMvc.perform(get(String.format(PUNCH_PHOTO_ENDPOINT_TEMPLATE, 101)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("unexpected-principal", null, List.of())
        );

        mockMvc.perform(get(String.format(PUNCH_PHOTO_ENDPOINT_TEMPLATE, 101)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(attendancePunchService);
    }

    @Test
    void shouldReturn404WhenPhotoOrPunchIsMissingOrOwnedByAnotherEmployee() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);
        when(attendancePunchService.getEmployeePunchPhoto(AUTHENTICATED_EMPLOYEE_ID, 404L))
                .thenThrow(new ResourceNotFoundException("Attendance punch not found"));

        MvcResult result = mockMvc.perform(get(String.format(PUNCH_PHOTO_ENDPOINT_TEMPLATE, 404)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Attendance punch not found"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(INTERNAL_STORAGE_KEY, "/", "\\");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "-42"})
    void shouldRejectZeroOrNegativePunchIdsWith400(String invalidPunchId) throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);

        mockMvc.perform(get(String.format(PUNCH_PHOTO_ENDPOINT_TEMPLATE, invalidPunchId)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        verifyNoInteractions(attendancePunchService);
    }

    @Test
    void shouldRejectNonNumericPunchIdWith400AndGenericSafeErrorBody() throws Exception {
        authenticateAs(AUTHENTICATED_EMPLOYEE_ID);

        MvcResult result = mockMvc.perform(get(String.format(PUNCH_PHOTO_ENDPOINT_TEMPLATE, "not-a-number")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("not-a-number", "MethodArgumentTypeMismatch", "NumberFormatException");
        verifyNoInteractions(attendancePunchService);
    }

    private static void authenticateAs(String employeeId) {
        EmployeeUserDetails principal = new EmployeeUserDetails(
                employeeId,
                "employee@example.test",
                "$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000"
        );
        principal.eraseCredentials();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities())
        );
    }

    private static MockMultipartFile samplePhotoFile() {
        return new MockMultipartFile(
                "photo",
                "selfie.png",
                "image/png",
                "sample-png-bytes".getBytes(StandardCharsets.UTF_8)
        );
    }

    private static AttendancePunch samplePunch(Long punchId, PunchType punchType, Double latitude, Double longitude) {
        Employee employee = Employee.builder()
                .id(42L)
                .employeeId(AUTHENTICATED_EMPLOYEE_ID)
                .employeeName("Sample Employee")
                .email("employee@example.test")
                .phoneNumber("+15550100100")
                .department("Engineering")
                .password("$2a$10$dummyhashedpasswordvaluefortestingonly0000000000000")
                .build();

        AttendancePunch punch = new AttendancePunch(
                employee,
                SERVER_IST_DATE,
                punchType,
                SERVER_PUNCHED_AT,
                punchType.getScheduledTime(),
                PunchTimingStatus.ON_TIME,
                0,
                latitude,
                longitude,
                INTERNAL_STORAGE_KEY,
                "image/png",
                SERVER_PUNCHED_AT
        );
        ReflectionTestUtils.setField(punch, "id", punchId);
        return punch;
    }
}
