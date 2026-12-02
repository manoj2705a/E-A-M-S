package eams.backend.exception;

/**
 * Domain exception thrown when a unique resource constraint (such as employee ID or email) conflicts.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
