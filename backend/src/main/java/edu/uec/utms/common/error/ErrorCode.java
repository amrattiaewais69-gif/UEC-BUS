package edu.uec.utms.common.error;

import org.springframework.http.HttpStatus;

/** Stable machine-readable error codes (API.md §1) with HTTP mapping. */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.UNPROCESSABLE_ENTITY),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    CONFLICT(HttpStatus.CONFLICT),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT),
    INVALID_STATE_TRANSITION(HttpStatus.CONFLICT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    ACCOUNT_LOCKED(HttpStatus.LOCKED),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN),
    EMAIL_DOMAIN_INVALID(HttpStatus.UNPROCESSABLE_ENTITY),
    CAPACITY_FULL(HttpStatus.CONFLICT),
    NO_AVAILABLE_SEAT(HttpStatus.CONFLICT),
    SUBSCRIPTION_NOT_ACTIVE(HttpStatus.CONFLICT),
    SUBSCRIPTION_EXPIRED(HttpStatus.CONFLICT),
    QR_INVALID(HttpStatus.NOT_FOUND),
    QR_REVOKED(HttpStatus.CONFLICT),
    QR_ALREADY_USED(HttpStatus.CONFLICT),
    QR_WRONG_ROUTE(HttpStatus.CONFLICT),
    QR_WRONG_TRIP(HttpStatus.CONFLICT),
    FEE_MISMATCH(HttpStatus.UNPROCESSABLE_ENTITY),
    TRIP_NOT_ACTIVE(HttpStatus.CONFLICT),
    TRIP_ALREADY_STARTED(HttpStatus.CONFLICT),
    TRIP_CLOSED(HttpStatus.CONFLICT),
    PAYMENT_ALREADY_CONFIRMED(HttpStatus.CONFLICT),
    UNAUTHORIZED_SCANNER(HttpStatus.FORBIDDEN),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
