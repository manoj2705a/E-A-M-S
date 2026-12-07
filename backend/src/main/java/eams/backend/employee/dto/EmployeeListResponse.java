
package eams.backend.employee.dto;

import eams.backend.employee.entity.Employee;
import eams.backend.employee.entity.Role;

public record EmployeeListResponse(
        String employeeId,
        String employeeName,
        String email,
        String phoneNumber,
        String department,
        Role role
) {
    public static EmployeeListResponse fromEmployee(Employee employee) {
        return new EmployeeListResponse(
                employee.getEmployeeId(),
                employee.getEmployeeName(),
                employee.getEmail(),
                employee.getPhoneNumber(),
                employee.getDepartment(),
                employee.getRole()
        );
    }
}
