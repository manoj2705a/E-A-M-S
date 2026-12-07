
package eams.backend.employee.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import eams.backend.employee.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateEmployeeRequest(

        @NotBlank
        @Size(min = 2, max = 100)
        String employeeName,

        @NotBlank
        @Size(min = 3, max = 50)
        @Pattern(regexp = "^[A-Za-z0-9_-]+$")
        String employeeId,

        @NotBlank
        @Email
        @Size(max = 150)
        String email,

        @NotBlank
        @Pattern(regexp = "^\\+?[0-9]{10,15}$")
        String phoneNumber,

        @NotBlank
        @Size(min = 2, max = 100)
        String department,

        @NotNull
        Role role,

        @NotBlank
        @Size(min = 8, max = 72)
        @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S+$"
        )
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String password
) {
}
