package eams.backend.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * Immutable JSON error response returned across API endpoints.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        boolean success,
        String message,
        Map<String, String> errors
) {

    public static ErrorResponse of(String message) {
        return new ErrorResponse(false, message, null);
    }

    public static ErrorResponse validation(String message, Map<String, String> errors) {
        return new ErrorResponse(false, message, errors == null ? Map.of() : Map.copyOf(errors));
    }
}
