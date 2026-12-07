package eams.backend.hr.dto;

import eams.backend.employee.dto.EmployeeResponse;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Objects;

/**
 * Immutable paginated response DTO containing safe employee details for HR directory views.
 */
public record HrEmployeeListResponse(
        boolean success,
        String message,
        List<EmployeeResponse.EmployeeProfile> employees,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious
) {

    public HrEmployeeListResponse {
        employees = employees == null ? List.of() : List.copyOf(employees);
    }

    public static HrEmployeeListResponse fromPage(Page<EmployeeResponse.EmployeeProfile> employeePage) {
        Objects.requireNonNull(employeePage, "Employee page must not be null.");
        return new HrEmployeeListResponse(
                true,
                "Employees fetched successfully",
                employeePage.getContent(),
                employeePage.getNumber(),
                employeePage.getSize(),
                employeePage.getTotalElements(),
                employeePage.getTotalPages(),
                employeePage.hasNext(),
                employeePage.hasPrevious()
        );
    }

    @Override
    public String toString() {
        return "HrEmployeeListResponse["
                + "success=" + success
                + ", message=" + message
                + ", employees=[PROTECTED, count=" + employees.size() + "]"
                + ", page=" + page
                + ", size=" + size
                + ", totalElements=" + totalElements
                + ", totalPages=" + totalPages
                + ", hasNext=" + hasNext
                + ", hasPrevious=" + hasPrevious
                + "]";
    }
}
