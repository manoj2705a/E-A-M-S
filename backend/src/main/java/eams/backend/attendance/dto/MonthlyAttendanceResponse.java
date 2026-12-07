package eams.backend.attendance.dto;

import java.util.List;

public class MonthlyAttendanceResponse {

    private Long employeeId;
    private int year;
    private int month;
    private int presentDays;
    private int absentDays;
    private double totalWorkingHours;
    private List<DailyAttendanceResponse> records;

    public MonthlyAttendanceResponse(Long employeeId, int year, int month,
                                     int presentDays, int absentDays,
                                     double totalWorkingHours,
                                     List<DailyAttendanceResponse> records) {
        this.employeeId = employeeId;
        this.year = year;
        this.month = month;
        this.presentDays = presentDays;
        this.absentDays = absentDays;
        this.totalWorkingHours = totalWorkingHours;
        this.records = records;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public int getYear() {
        return year;
    }

    public int getMonth() {
        return month;
    }

    public int getPresentDays() {
        return presentDays;
    }

    public int getAbsentDays() {
        return absentDays;
    }

    public double getTotalWorkingHours() {
        return totalWorkingHours;
    }

    public List<DailyAttendanceResponse> getRecords() {
        return records;
    }
}
