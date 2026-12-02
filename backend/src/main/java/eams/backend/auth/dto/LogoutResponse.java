package eams.backend.auth.dto;

/**
 * Immutable response DTO returned after successful employee logout.
 */
public record LogoutResponse(
        boolean success,
        String message
) {

    public static LogoutResponse loggedOut() {
        return new LogoutResponse(true, "Logout successful");
    }
}
