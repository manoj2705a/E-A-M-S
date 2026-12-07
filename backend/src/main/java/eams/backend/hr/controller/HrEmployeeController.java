package eams.backend.hr.controller;

import eams.backend.attendance.entity.PunchType;
import eams.backend.attendance.service.AttendancePunchService;
import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.entity.Role;
import eams.backend.employee.service.EmployeeService;
import eams.backend.hr.dto.HrEmployeeAttendanceResponse;
import eams.backend.hr.dto.HrEmployeeListResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * REST controller exposing HR-only read endpoints for viewing employee details and attendance.
 */
@RestController
@Validated
@RequestMapping("/api/hr/employees")
@PreAuthorize("hasRole('HR')")
public class HrEmployeeController {

    private final EmployeeService employeeService;
    private final AttendancePunchService attendancePunchService;

    public HrEmployeeController(
            EmployeeService employeeService,
            AttendancePunchService attendancePunchService) {
        this.employeeService = employeeService;
        this.attendancePunchService = attendancePunchService;
    }

    /**
     * Retrieves a paginated list of employees with optional search and filtering.
     */
    @GetMapping
    public ResponseEntity<HrEmployeeListResponse> listEmployees(
            @AuthenticationPrincipal EmployeeUserDetails principal,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "department", required = false) String department,
            @RequestParam(name = "role", required = false) Role role,
            @RequestParam(name = "enabled", required = false) Boolean enabled,
            @RequestParam(name = "page", defaultValue = "0") @Min(value = 0, message = "Page index must be 0 or greater") int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(value = 1, message = "Page size must be at least 1") @Max(value = 100, message = "Page size must not exceed 100") int size) {
        requireAuthenticatedPrincipal(principal);
        return ResponseEntity.ok(employeeService.getEmployeesForHr(search, department, role, enabled, page, size));
    }

    /**
     * Retrieves safe details for one employee identified by business {@code employeeId}.
     */
    @GetMapping("/{employeeId}")
    public ResponseEntity<EmployeeResponse> getEmployeeById(
            @AuthenticationPrincipal EmployeeUserDetails principal,
            @PathVariable("employeeId") String employeeId) {
        requireAuthenticatedPrincipal(principal);
        return ResponseEntity.ok(employeeService.getEmployeeDetailsForHr(employeeId));
    }

    /**
     * Retrieves chronological attendance punches for one employee identified by business {@code employeeId},
     * optionally filtered by date range and {@link PunchType}.
     */
    @GetMapping("/{employeeId}/attendance")
    public ResponseEntity<HrEmployeeAttendanceResponse> getEmployeeAttendance(
            @AuthenticationPrincipal EmployeeUserDetails principal,
            @PathVariable("employeeId") String employeeId,
            @RequestParam(name = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "punchType", required = false) PunchType punchType) {
        requireAuthenticatedPrincipal(principal);
        AttendancePunchService.HrAttendanceHistory history =
                attendancePunchService.getEmployeePunchHistoryForHr(employeeId, fromDate, toDate, punchType);
        return ResponseEntity.ok(HrEmployeeAttendanceResponse.from(history, punchType));
    }

    private static void requireAuthenticatedPrincipal(EmployeeUserDetails principal) {
        if (principal == null || principal.getEmployeeId() == null || principal.getEmployeeId().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized");
        }
    }
}
