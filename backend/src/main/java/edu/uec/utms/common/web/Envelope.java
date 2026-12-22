package edu.uec.utms.common.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import edu.uec.utms.common.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.List;

/**
 * Single response envelope for every API response (success + error),
 * per API.md. Nulls are omitted by Jackson config.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Envelope<T>(
        boolean success,
        T data,
        String code,
        String message,
        String timestamp,
        String traceId,
        List<FieldError> errors) {

    private static final Logger log = LoggerFactory.getLogger(Envelope.class);

    public record FieldError(String field, String message) {}

    public static <T> Envelope<T> ok(T data) {
        return new Envelope<>(true, data, null, null, Instant.now().toString(), TraceIds.current(), null);
    }

    public static Envelope<Void> ok() {
        return ok(null);
    }

    public static <T> Envelope<PageData<T>> page(Page<T> page) {
        return ok(PageData.from(page));
    }

    public static Envelope<Void> error(ErrorCode code, String message) {
        return error(code, message, null);
    }

    public static Envelope<Void> error(ErrorCode code, String message, List<FieldError> errors) {
        return new Envelope<>(false, null, code.name(), message, Instant.now().toString(),
                TraceIds.current(), errors);
    }
}
