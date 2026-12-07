package eams.backend.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Centralized REST exception handler producing safe, consistent {@link ErrorResponse} payloads
 * without exposing stack traces, credentials, or internal implementation details.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final int MAX_CAUSE_DEPTH = 16;
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";
    private static final String ACCESS_DENIED_MESSAGE = "Access denied";
    private static final String RESOURCE_NOT_FOUND_MESSAGE = "Resource not found";
    private static final String VALIDATION_FAILED_MESSAGE = "Validation failed";
    private static final String INVALID_BODY_MESSAGE = "Invalid request body";
    private static final String INVALID_REQUEST_MESSAGE = "Invalid request parameters";
    private static final String MISSING_MULTIPART_PART_MESSAGE = "Required request part is missing";
    private static final String INVALID_MULTIPART_MESSAGE = "Invalid multipart request";
    private static final String FILE_TOO_LARGE_MESSAGE = "Uploaded file exceeds the maximum allowed size";
    private static final String DUPLICATE_ACCOUNT_MESSAGE = "Employee ID or email is already registered";
    private static final String DUPLICATE_EMPLOYEE_ID_MESSAGE = "Employee ID is already registered";
    private static final String DUPLICATE_EMAIL_MESSAGE = "Email is already registered";
    private static final String DUPLICATE_ATTENDANCE_MESSAGE = "Attendance punch already recorded for today.";
    private static final String DUPLICATE_TOKEN_MESSAGE = "Token has already been revoked";
    private static final String FOREIGN_KEY_CONFLICT_MESSAGE = "Operation conflicts with a referenced record";
    private static final String DATA_INTEGRITY_CONFLICT_MESSAGE = "Database integrity constraint violated";
    private static final String METHOD_NOT_ALLOWED_MESSAGE = "Method not allowed";
    private static final String UNSUPPORTED_MEDIA_TYPE_MESSAGE = "Unsupported media type";
    private static final String UNEXPECTED_ERROR_MESSAGE = "An unexpected error occurred";

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthenticationException(AuthenticationException ex) {
        return buildErrorResponse(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS_MESSAGE);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDeniedException(AccessDeniedException ex) {
        return buildErrorResponse(HttpStatus.FORBIDDEN, ACCESS_DENIED_MESSAGE);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            String message = fieldError.getDefaultMessage() != null
                    ? fieldError.getDefaultMessage()
                    : "Invalid value";
            fieldErrors.putIfAbsent(fieldError.getField(), message);
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.validation(VALIDATION_FAILED_MESSAGE, fieldErrors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolationException(ConstraintViolationException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath() != null ? violation.getPropertyPath().toString() : "parameter";
            String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
            String message = violation.getMessage() != null ? violation.getMessage() : "Invalid value";
            fieldErrors.putIfAbsent(field, message);
        }
        if (fieldErrors.isEmpty()) {
            return buildErrorResponse(HttpStatus.BAD_REQUEST, INVALID_REQUEST_MESSAGE);
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.validation(VALIDATION_FAILED_MESSAGE, fieldErrors));
    }

    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            HandlerMethodValidationException.class
    })
    public ResponseEntity<ErrorResponse> handleInvalidRequestParameters(Exception ex) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, INVALID_REQUEST_MESSAGE);
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingMultipartPart(MissingServletRequestPartException ex) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, MISSING_MULTIPART_PART_MESSAGE);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableMessage(HttpMessageNotReadableException ex) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, INVALID_BODY_MESSAGE);
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateResource(DuplicateResourceException ex) {
        return buildErrorResponse(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFound(ResourceNotFoundException ex) {
        String message = (ex.getMessage() != null && !ex.getMessage().isBlank())
                ? ex.getMessage()
                : RESOURCE_NOT_FOUND_MESSAGE;
        return buildErrorResponse(HttpStatus.NOT_FOUND, message);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> handleEndpointNotFound(Exception ex) {
        return buildErrorResponse(HttpStatus.NOT_FOUND, RESOURCE_NOT_FOUND_MESSAGE);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        return buildErrorResponse(HttpStatus.CONFLICT, resolveDataIntegrityMessage(ex));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return buildErrorResponse(HttpStatus.METHOD_NOT_ALLOWED, METHOD_NOT_ALLOWED_MESSAGE);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        return buildErrorResponse(HttpStatus.UNSUPPORTED_MEDIA_TYPE, UNSUPPORTED_MEDIA_TYPE_MESSAGE);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, INVALID_REQUEST_MESSAGE);
    }

    @ExceptionHandler(InvalidDateRangeException.class)
    public ResponseEntity<ErrorResponse> handleInvalidDateRange(InvalidDateRangeException ex) {
        String message = (ex.getMessage() != null && !ex.getMessage().isBlank())
                ? ex.getMessage()
                : INVALID_REQUEST_MESSAGE;
        return buildErrorResponse(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        return buildErrorResponse(HttpStatus.CONTENT_TOO_LARGE, FILE_TOO_LARGE_MESSAGE);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipartException(MultipartException ex) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, INVALID_MULTIPART_MESSAGE);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpectedException(Exception ex) {
        return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, UNEXPECTED_ERROR_MESSAGE);
    }

    private static String resolveDataIntegrityMessage(DataIntegrityViolationException ex) {
        String constraintName = extractConstraintName(ex);
        if (constraintName != null) {
            if (constraintName.contains("uk_employees_employee_id")) {
                return DUPLICATE_EMPLOYEE_ID_MESSAGE;
            }
            if (constraintName.contains("uk_employees_email")) {
                return DUPLICATE_EMAIL_MESSAGE;
            }
            if (constraintName.contains("uk_attendance_punches_employee_date_type")) {
                return DUPLICATE_ATTENDANCE_MESSAGE;
            }
            if (constraintName.contains("uk_revoked_tokens_token_hash")) {
                return DUPLICATE_TOKEN_MESSAGE;
            }
            if (constraintName.contains("fk_")) {
                return FOREIGN_KEY_CONFLICT_MESSAGE;
            }
            return DATA_INTEGRITY_CONFLICT_MESSAGE;
        }

        String rawMessage = ex.getMessage();
        if (rawMessage != null && rawMessage.toLowerCase(Locale.ROOT).contains("uk_employees")) {
            return DUPLICATE_ACCOUNT_MESSAGE;
        }
        return DATA_INTEGRITY_CONFLICT_MESSAGE;
    }

    private static String extractConstraintName(Throwable root) {
        Throwable current = root;
        int depth = 0;
        while (current != null && depth < MAX_CAUSE_DEPTH) {
            if (current instanceof org.hibernate.exception.ConstraintViolationException hibernateCve) {
                String constraintName = hibernateCve.getConstraintName();
                if (constraintName != null && !constraintName.isBlank()) {
                    return constraintName.replace("\"", "")
                            .replace("`", "")
                            .trim()
                            .toLowerCase(Locale.ROOT);
                }
            }
            current = current.getCause();
            depth++;
        }
        return null;
    }

    private ResponseEntity<ErrorResponse> buildErrorResponse(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ErrorResponse.of(message));
    }
}
