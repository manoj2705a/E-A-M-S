package eams.backend.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/**
 * Immutable request DTO for new employee registration.
 */
public record RegisterRequest(
        @NotBlank(message = "Employee name is required")
        @Size(min = 2, max = 100, message = "Employee name must be between 2 and 100 characters")
        String employeeName,

        @NotBlank(message = "Employee ID is required")
        @Size(min = 3, max = 50, message = "Employee ID must be between 3 and 50 characters")
        @Pattern(
                regexp = "^[A-Za-z0-9_-]+$",
                message = "Employee ID may contain only letters, numbers, hyphens, and underscores"
        )
        String employeeId,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email,

        @NotBlank(message = "Phone number is required")
        @Size(max = 20, message = "Phone number must not exceed 20 characters")
        @Pattern(
                regexp = "^\\+?[0-9]{10,15}$",
                message = "Phone number must contain 10 to 15 digits and may start with +"
        )
        String phoneNumber,

        @NotBlank(message = "Department is required")
        @Size(min = 2, max = 100, message = "Department must be between 2 and 100 characters")
        String department,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S+$",
                message = "Password must contain uppercase, lowercase, digit, special character, and no whitespace"
        )
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String password
) {

    public RegisterRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString() {
        return "RegisterRequest["
                + "employeeName=[PROTECTED]"
                + ", employeeId=[PROTECTED]"
                + ", email=[PROTECTED]"
                + ", phoneNumber=[PROTECTED]"
                + ", department=[PROTECTED]"
                + ", password=[PROTECTED]"
                + "]";
    }
}
