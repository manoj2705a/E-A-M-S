package eams.backend.auth.dto;

/**
 * Immutable response DTO returned after successful employee registration.
 */
public record RegisterResponse(
        boolean success,
        String message
) {

    public static RegisterResponse registeredSuccessfully() {
        return new RegisterResponse(true, "Employee registered successfully");
    }
}
