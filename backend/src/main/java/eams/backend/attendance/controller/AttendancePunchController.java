package eams.backend.attendance.controller;

import eams.backend.attendance.dto.AttendancePunchRequest;
import eams.backend.attendance.dto.AttendancePunchResponse;
import eams.backend.attendance.entity.AttendancePunch;
import eams.backend.attendance.service.AttendancePunchService;
import eams.backend.auth.security.EmployeeUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * REST controller exposing employee-scoped attendance punch endpoints.
 */
@RestController
@RequestMapping("/api/attendance")
public class AttendancePunchController {

    private static final String PUNCH_PHOTO_PATH_TEMPLATE = "/api/attendance/punches/%s/photo";
    private static final String CACHE_CONTROL_PRIVATE_NO_STORE = "private, no-store";
    private static final String CONTENT_TYPE_OPTIONS_NOSNIFF = "nosniff";
    private static final String X_CONTENT_TYPE_OPTIONS_HEADER = "X-Content-Type-Options";

    private final AttendancePunchService attendancePunchService;

    public AttendancePunchController(AttendancePunchService attendancePunchService) {
        this.attendancePunchService = attendancePunchService;
    }

    /**
     * Records a scheduled attendance punch for the currently authenticated employee.
     */
    @PostMapping(value = "/punches", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttendancePunchResponse> recordPunch(
            @AuthenticationPrincipal EmployeeUserDetails principal,
            @Valid @ModelAttribute AttendancePunchRequest request) {
        String employeeId = requireAuthenticatedEmployeeId(principal);
        if (request == null) {
            throw new IllegalArgumentException("Attendance punch request must not be null.");
        }

        AttendancePunch savedPunch = attendancePunchService.recordPunch(
                employeeId,
                request.punchType(),
                request.photo(),
                request.latitude(),
                request.longitude()
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(AttendancePunchResponse.from(savedPunch, buildPhotoUrl(savedPunch)));
    }

    /**
     * Retrieves chronological attendance punches for the currently authenticated employee.
     */
    @GetMapping("/punches")
    public ResponseEntity<List<AttendancePunchResponse>> getPunchHistory(
            @AuthenticationPrincipal EmployeeUserDetails principal,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate) {
        String employeeId = requireAuthenticatedEmployeeId(principal);
        LocalDate parsedStartDate = parseIsoDate(startDate);
        LocalDate parsedEndDate = parseIsoDate(endDate);

        List<AttendancePunchResponse> history = attendancePunchService
                .getEmployeePunchHistory(employeeId, parsedStartDate, parsedEndDate)
                .stream()
                .map(punch -> AttendancePunchResponse.from(punch, buildPhotoUrl(punch)))
                .toList();

        return ResponseEntity.ok(history);
    }

    /**
     * Retrieves the captured photo bytes for one punch owned by the currently authenticated employee.
     */
    @GetMapping("/punches/{punchId}/photo")
    public ResponseEntity<byte[]> getPunchPhoto(
            @AuthenticationPrincipal EmployeeUserDetails principal,
            @PathVariable("punchId") Long punchId) {
        String employeeId = requireAuthenticatedEmployeeId(principal);
        if (punchId == null || punchId <= 0L) {
            throw new IllegalArgumentException("Punch ID must be a positive number.");
        }

        AttendancePunchService.PunchPhotoPayload payload =
                attendancePunchService.getEmployeePunchPhoto(employeeId, punchId);

        ContentDisposition contentDisposition = ContentDisposition.inline()
                .filename(safeFilenameFor(payload.contentType()))
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(payload.contentType()))
                .header(X_CONTENT_TYPE_OPTIONS_HEADER, CONTENT_TYPE_OPTIONS_NOSNIFF)
                .header(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL_PRIVATE_NO_STORE)
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .body(payload.bytes());
    }

    private static String safeFilenameFor(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "punch-photo.jpg";
            case "image/png" -> "punch-photo.png";
            case "image/webp" -> "punch-photo.webp";
            default -> "punch-photo";
        };
    }

    private static String requireAuthenticatedEmployeeId(EmployeeUserDetails principal) {
        if (principal == null || principal.getEmployeeId() == null || principal.getEmployeeId().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized");
        }
        return principal.getEmployeeId();
    }

    private static LocalDate parseIsoDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(rawDate.trim(), DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Date must follow ISO format yyyy-MM-dd.", ex);
        }
    }

    private static String buildPhotoUrl(AttendancePunch punch) {
        return String.format(PUNCH_PHOTO_PATH_TEMPLATE, punch.getId());
    }
}
