package eams.backend.attendance.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import eams.backend.attendance.Attendance;
import eams.backend.attendance.dto.DailyAttendanceResponse;
import eams.backend.attendance.dto.MonthlyAttendanceResponse;
import eams.backend.attendance.repository.AttendanceRepository;

@Service
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;

    public AttendanceService(AttendanceRepository attendanceRepository) {
        this.attendanceRepository = attendanceRepository;
    }

    public DailyAttendanceResponse getDailyAttendance(Long employeeId, LocalDate date) {

        List<Attendance> records =
                attendanceRepository.findByEmployeeIdAndAttendanceDate(employeeId, date);

        if (records.isEmpty()) {
            return null;
        }

        return toDailyResponse(records.get(0));
    }

    public MonthlyAttendanceResponse getMonthlyAttendance(Long employeeId, int year, int month) {

        YearMonth yearMonth = YearMonth.of(year, month);
        LocalDate startDate = yearMonth.atDay(1);
        LocalDate endDate = yearMonth.atEndOfMonth();

        List<Attendance> rows =
                attendanceRepository.findByEmployeeIdAndAttendanceDateBetween(
                        employeeId, startDate, endDate);

        int presentDays = 0;
        int absentDays = 0;
        double totalHours = 0.0;
        List<DailyAttendanceResponse> records = new ArrayList<>();

        for (Attendance attendance : rows) {

            DailyAttendanceResponse day = toDailyResponse(attendance);
            records.add(day);
            totalHours += day.getWorkingHours();

            if ("PRESENT".equalsIgnoreCase(attendance.getStatus())) {
                presentDays++;
            }
            if ("ABSENT".equalsIgnoreCase(attendance.getStatus())) {
                absentDays++;
            }
        }

        totalHours = roundToTwoDecimals(totalHours);

        return new MonthlyAttendanceResponse(
                employeeId, year, month, presentDays, absentDays, totalHours, records);
    }

    public List<DailyAttendanceResponse> searchAttendance(LocalDate date, Long employeeId) {

        List<Attendance> rows = (employeeId == null)
                ? attendanceRepository.findByAttendanceDate(date)
                : attendanceRepository.findByEmployeeIdAndAttendanceDate(employeeId, date);

        List<DailyAttendanceResponse> result = new ArrayList<>();

        for (Attendance attendance : rows) {
            result.add(toDailyResponse(attendance));
        }

        return result;
    }

    private DailyAttendanceResponse toDailyResponse(Attendance attendance) {

        return new DailyAttendanceResponse(
                attendance.getEmployeeId(),
                attendance.getAttendanceDate(),
                attendance.getCheckIn(),
                attendance.getCheckOut(),
                attendance.getStatus(),
                calculateWorkingHours(attendance.getCheckIn(), attendance.getCheckOut()));
    }

    private double calculateWorkingHours(LocalTime checkIn, LocalTime checkOut) {

        if (checkIn == null || checkOut == null) {
            return 0.0;
        }

        long minutes = Duration.between(checkIn, checkOut).toMinutes();

        if (minutes < 0) {
            minutes = minutes + (24 * 60);
        }

        return roundToTwoDecimals(minutes / 60.0);
    }

    private double roundToTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
