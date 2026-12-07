package eams.backend.exception;

/**
 * Domain exception thrown when an attendance history date range exceeds the permitted maximum span.
 */
public class InvalidDateRangeException extends IllegalArgumentException {

    public InvalidDateRangeException(String message) {
        super(message);
    }
}
