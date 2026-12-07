package eams.backend.hr.controller;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.service.AttendancePunchService;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.hr.dto.HrAttendanceReportResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * REST controller exposing HR-only attendance report endpoints.
 */
@RestController
@Validated
@RequestMapping("/api/hr/attendance")
@PreAuthorize("hasRole('HR')")
public class HrAttendanceController {

    private final AttendancePunchService attendancePunchService;

    public HrAttendanceController(AttendancePunchService attendancePunchService) {
        this.attendancePunchService = attendancePunchService;
    }

    /**
     * Generates a paginated, chronologically ordered attendance report across employees
     * with optional date-range, employee, department, punch-type, and timing-status filters.
     */
    @GetMapping("/reports")
    public ResponseEntity<HrAttendanceReportResponse> getAttendanceReport(
            @AuthenticationPrincipal EmployeeUserDetails principal,
            @RequestParam(name = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "employeeId", required = false) String employeeId,
            @RequestParam(name = "department", required = false) String department,
            @RequestParam(name = "punchType", required = false) PunchType punchType,
            @RequestParam(name = "timingStatus", required = false) PunchTimingStatus timingStatus,
            @RequestParam(name = "page", defaultValue = "0") @Min(value = 0, message = "Page index must be 0 or greater") int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(value = 1, message = "Page size must be at least 1") @Max(value = 100, message = "Page size must not exceed 100") int size) {
        if (principal == null || principal.getEmployeeId() == null || principal.getEmployeeId().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized");
        }
        return ResponseEntity.ok(attendancePunchService.generateAttendanceReport(
                fromDate, toDate, employeeId, department, punchType, timingStatus, page, size
        ));
    }
}
