package edu.uec.utms.common.error;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.TraceIds;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * Central exception handling -> stable error envelope.
 * Never exposes stack traces, SQL or internal details (spec §41).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Envelope<Void>> handleApi(ApiException ex, HttpServletRequest req) {
        return ResponseEntity.status(ex.getCode().status())
                .body(Envelope.error(ex.getCode(), ex.getMessage(), ex.getFieldErrors()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Envelope<Void>> handleValidation(MethodArgumentNotValidException ex) {
        List<Envelope.FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> new Envelope.FieldError(f.getField(), f.getDefaultMessage()))
                .toList();
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .body(Envelope.error(ErrorCode.VALIDATION_FAILED,
                        "One or more fields are invalid.", errors));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Envelope<Void>> handleMalformed(Exception ex) {
        return ResponseEntity.status(ErrorCode.MALFORMED_REQUEST.status())
                .body(Envelope.error(ErrorCode.MALFORMED_REQUEST, "Malformed request."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Envelope<Void>> handleMethod(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.status())
                .body(Envelope.error(ErrorCode.METHOD_NOT_ALLOWED, "Method not allowed."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Envelope<Void>> handleNoResource(NoResourceFoundException ex) {
        return ResponseEntity.status(ErrorCode.NOT_FOUND.status())
                .body(Envelope.error(ErrorCode.NOT_FOUND, "Resource not found."));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Envelope<Void>> handleAuthentication(AuthenticationException ex) {
        return ResponseEntity.status(ErrorCode.UNAUTHENTICATED.status())
                .body(Envelope.error(ErrorCode.UNAUTHENTICATED,
                        ex instanceof DisabledException ? "Account disabled." : "Authentication required."));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Envelope<Void>> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(ErrorCode.INVALID_CREDENTIALS.status())
                .body(Envelope.error(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password."));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Envelope<Void>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(ErrorCode.FORBIDDEN.status())
                .body(Envelope.error(ErrorCode.FORBIDDEN, "Access denied."));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Envelope<Void>> handleDataIntegrity(
            org.springframework.dao.DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(ErrorCode.CONFLICT.status())
                .body(Envelope.error(ErrorCode.CONFLICT, "The request conflicts with existing data."));
    }

    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Envelope<Void>> handleOptimistic(
            org.springframework.orm.ObjectOptimisticLockingFailureException ex) {
        return ResponseEntity.status(ErrorCode.CONFLICT.status())
                .body(Envelope.error(ErrorCode.CONFLICT,
                        "The record was modified by someone else. Please refresh and try again."));
    }

    @ExceptionHandler(org.springframework.data.mapping.PropertyReferenceException.class)
    public ResponseEntity<Envelope<Void>> handleBadSort(
            org.springframework.data.mapping.PropertyReferenceException ex) {
        return ResponseEntity.status(ErrorCode.MALFORMED_REQUEST.status())
                .body(Envelope.error(ErrorCode.MALFORMED_REQUEST, "Invalid sort field."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Envelope<Void>> handleUnexpected(Exception ex, HttpServletRequest req) {
        log.error("Unhandled error on {} {} [traceId={}]", req.getMethod(), req.getRequestURI(),
                TraceIds.current(), ex);
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.status())
                .body(Envelope.error(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred."));
    }
}
