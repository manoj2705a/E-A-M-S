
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
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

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
            @RequestParam int month) {

        if (month < 1 || month > 12) {
            return ResponseEntity.badRequest()
                    .body("month must be between 1 and 12");
        }

        MonthlyAttendanceResponse response =
                attendanceService.getMonthlyAttendance(employeeId, year, month);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<List<DailyAttendanceResponse>> searchAttendance(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long employeeId) {

        List<DailyAttendanceResponse> records =
                attendanceService.searchAttendance(date, employeeId);

        return ResponseEntity.ok(records);
    }
}
