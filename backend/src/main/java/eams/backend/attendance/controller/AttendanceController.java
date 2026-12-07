
package eams.backend.attendance.controller;

import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import eams.backend.attendance.dto.DailyAttendanceResponse;
import eams.backend.attendance.dto.MonthlyAttendanceResponse;
import eams.backend.attendance.service.AttendanceService;
import eams.backend.auth.security.EmployeeUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.AccessDeniedException;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @GetMapping("/daily")
    public ResponseEntity<?> getDailyAttendance(
        @RequestParam Long employeeId,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @AuthenticationPrincipal EmployeeUserDetails principal) {
          if (!isHr(principal)) {
          employeeId = getOwnEmployeeId(principal);
          }
        DailyAttendanceResponse response =
                attendanceService.getDailyAttendance(employeeId, date);

        if (response == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body("No attendance found for employee " + employeeId + " on " + date);
        }

        return ResponseEntity.ok(response);
    }

    @GetMapping("/monthly")
    public ResponseEntity<?> getMonthlyAttendance(
            @RequestParam Long employeeId,
            @RequestParam int year,
            @RequestParam int month,
            @AuthenticationPrincipal EmployeeUserDetails principal) {

        if (month < 1 || month > 12) {
            return ResponseEntity.badRequest()
                    .body("month must be between 1 and 12");
        }
        if (!isHr(principal)) {
        employeeId = getOwnEmployeeId(principal);
        }
        MonthlyAttendanceResponse response =
                attendanceService.getMonthlyAttendance(employeeId, year, month);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<List<DailyAttendanceResponse>> searchAttendance(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long employeeId,
            @AuthenticationPrincipal EmployeeUserDetails principal) {
              
            if (!isHr(principal)) {
            employeeId = getOwnEmployeeId(principal);
            }
        List<DailyAttendanceResponse> records =
                attendanceService.searchAttendance(date, employeeId);

        return ResponseEntity.ok(records);
    }
    private boolean isHr(EmployeeUserDetails principal) {
    return principal.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals("ROLE_HR"));
    }

    private Long getOwnEmployeeId(EmployeeUserDetails principal) {
        try {
            return Long.valueOf(principal.getEmployeeId());
        } catch (NumberFormatException e) {
            throw new AccessDeniedException("Invalid employee ID");
        }
    }
}
