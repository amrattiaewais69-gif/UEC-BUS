package edu.uec.utms.common.error;

import edu.uec.utms.common.web.Envelope;

import java.util.List;

/**
 * Business/application exception carrying a stable ErrorCode.
 * Message shown to clients must be safe (no internals, no PII).
 */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final transient List<Envelope.FieldError> fieldErrors;

    public ApiException(ErrorCode code, String message) {
        this(code, message, null, null);
    }

    public ApiException(ErrorCode code, String message, Throwable cause) {
        this(code, message, null, cause);
    }

    public ApiException(ErrorCode code, String message,
                        List<Envelope.FieldError> fieldErrors, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.fieldErrors = fieldErrors;
    }

    public ErrorCode getCode() {
        return code;
    }

    public List<Envelope.FieldError> getFieldErrors() {
        return fieldErrors;
    }

    public static ApiException notFound(String what) {
        return new ApiException(ErrorCode.NOT_FOUND, what + " not found.");
    }

    public static ApiException forbidden() {
        return new ApiException(ErrorCode.FORBIDDEN, "You are not allowed to perform this action.");
    }

    public static ApiException conflict(ErrorCode code, String message) {
        return new ApiException(code, message);
    }
}
