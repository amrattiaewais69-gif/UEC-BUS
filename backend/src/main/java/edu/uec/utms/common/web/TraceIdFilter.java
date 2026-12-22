package edu.uec.utms.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Assigns/propagates a trace id per request (X-Request-Id), logs access lines
 * and makes the id available as {@code traceId} in the error envelope.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String incoming = request.getHeader(TraceIds.HEADER);
        String traceId = (incoming != null && !incoming.isBlank() && incoming.length() <= 64
                && incoming.matches("[A-Za-z0-9\\-_]+"))
                ? incoming
                : UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        MDC.put(TraceIds.MDC_KEY, traceId);
        response.setHeader(TraceIds.HEADER, traceId);
        long start = System.currentTimeMillis();
        try {
            chain.doFilter(request, response);
        } finally {
            long duration = System.currentTimeMillis() - start;
            if (request.getRequestURI().startsWith("/api")) {
                org.slf4j.LoggerFactory.getLogger("edu.uec.utms.http").info(
                        "{} {} -> {} ({} ms)", request.getMethod(), request.getRequestURI(),
                        response.getStatus(), duration);
            }
            MDC.remove(TraceIds.MDC_KEY);
        }
    }
}
