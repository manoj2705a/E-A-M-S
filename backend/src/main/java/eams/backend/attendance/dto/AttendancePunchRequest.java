package eams.backend.attendance.dto;

import eams.backend.attendance.entity.PunchType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.multipart.MultipartFile;

/**
 * Immutable request DTO for recording an authenticated employee's attendance punch
 * with GPS coordinates and a captured photo.
 */
public record AttendancePunchRequest(
        @NotNull(message = "Punch type is required")
        PunchType punchType,

        @NotNull(message = "Latitude is required")
        @DecimalMin(value = "-90.0", inclusive = true, message = "Latitude must be between -90 and 90")
        @DecimalMax(value = "90.0", inclusive = true, message = "Latitude must be between -90 and 90")
        Double latitude,

        @NotNull(message = "Longitude is required")
        @DecimalMin(value = "-180.0", inclusive = true, message = "Longitude must be between -180 and 180")
        @DecimalMax(value = "180.0", inclusive = true, message = "Longitude must be between -180 and 180")
        Double longitude,

        @NotNull(message = "Photo is required")
        MultipartFile photo
) {

    @AssertTrue(message = "Latitude must be a finite number")
    public boolean isLatitudeFinite() {
        return latitude == null || Double.isFinite(latitude);
    }

    @AssertTrue(message = "Longitude must be a finite number")
    public boolean isLongitudeFinite() {
        return longitude == null || Double.isFinite(longitude);
    }

    @Override
    public String toString() {
        return "AttendancePunchRequest["
                + "punchType=" + punchType
                + ", latitude=[PROTECTED]"
                + ", longitude=[PROTECTED]"
                + ", photo=[PROTECTED]"
                + "]";
    }
}
