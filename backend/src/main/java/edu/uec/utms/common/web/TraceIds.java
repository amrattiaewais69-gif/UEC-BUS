package edu.uec.utms.common.web;

import org.slf4j.MDC;

import java.util.UUID;

/** Access to the per-request trace id (MDC). */
public final class TraceIds {
    public static final String MDC_KEY = "traceId";
    public static final String HEADER = "X-Request-Id";

    private TraceIds() {}

    public static String current() {
        String id = MDC.get(MDC_KEY);
        return id == null ? UUID.randomUUID().toString().replace("-", "").substring(0, 16) : id;
    }
}
