package eams.backend.attendance.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public class DailyAttendanceResponse {

    private Long employeeId;
    private LocalDate attendanceDate;
    private LocalTime checkIn;
    private LocalTime checkOut;
    private String status;
    private double workingHours;

    public DailyAttendanceResponse(Long employeeId, LocalDate attendanceDate,
                                   LocalTime checkIn, LocalTime checkOut,
                                   String status, double workingHours) {
        this.employeeId = employeeId;
        this.attendanceDate = attendanceDate;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.status = status;
        this.workingHours = workingHours;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public LocalTime getCheckIn() {
        return checkIn;
    }

    public LocalTime getCheckOut() {
        return checkOut;
    }

    public String getStatus() {
        return status;
    }

    public double getWorkingHours() {
        return workingHours;
    }
}
