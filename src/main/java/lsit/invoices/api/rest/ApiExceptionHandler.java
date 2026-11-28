package lsit.invoices.api.rest;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import lsit.invoices.api.rest.dto.ApiError;
import lsit.invoices.core.exception.ConcurrentChangeException;
import lsit.invoices.core.exception.DomainException;
import lsit.invoices.core.exception.IllegalStatusChangeException;
import lsit.invoices.core.exception.InvalidInputException;
import lsit.invoices.core.exception.NotAllowedException;
import lsit.invoices.core.exception.NotFoundException;

/**
 * Turns every error into the agreed format {status, code, message, timestamp}:
 * 400 invalid input, 401 not logged in, 403 wrong role, 404 not found (or another supplier's),
 * 409 illegal status change or concurrent change. Unknown errors become 500 without details.
 */
@RestControllerAdvice(basePackages = "lsit.invoices.api.rest")
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ApiError> domain(DomainException e) {
        HttpStatus status = switch (e) {
            case InvalidInputException ignored -> HttpStatus.BAD_REQUEST;
            case NotFoundException ignored -> HttpStatus.NOT_FOUND;
            case NotAllowedException ignored -> HttpStatus.FORBIDDEN;
            case IllegalStatusChangeException ignored -> HttpStatus.CONFLICT;
            case ConcurrentChangeException ignored -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return error(status, e.code(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError fe : e.getBindingResult().getFieldErrors()) {
            fields.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        ApiError body = new ApiError(400, "INVALID_INPUT", "Some fields are not valid", java.time.Instant.now(), fields);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            HandlerMethodValidationException.class})
    public ResponseEntity<ApiError> unreadable(Exception e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_INPUT",
                "The request could not be read. Check the JSON, the ids (UUID), the dates (yyyy-mm-dd) and the enum values.");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiError> duplicateKey(DuplicateKeyException e) {
        // Two requests created the same active invoice at the same moment; the database unique index stopped the second.
        return error(HttpStatus.CONFLICT, "CONCURRENT_CHANGE",
                "Another request stored the same invoice at the same time. Reload and check the status.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> forbidden(AccessDeniedException e) {
        return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "Your role does not allow this action");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> unauthorized(AuthenticationException e) {
        return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Log in with GitLab first");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> method(HttpRequestMethodNotSupportedException e) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception e) {
        log.error("Unexpected error", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong on our side");
    }

    private static ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(ApiError.of(status.value(), code, message));
    }
}
