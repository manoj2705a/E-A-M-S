package eams.backend.employee.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateEmployeeStatusRequest(

        @NotNull(message = "Active status is required")
        Boolean active

) {}