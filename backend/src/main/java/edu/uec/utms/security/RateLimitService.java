package edu.uec.utms.security;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding-window rate limiter (single node). Interface-shaped so a
 * Redis implementation can replace it without touching callers.
 */
@Service
public class RateLimitService {

    private static final int MAX_BUCKETS = 50_000;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean tryAcquire(String key, int limit, Duration window) {
        if (buckets.size() > MAX_BUCKETS) {
            buckets.entrySet().removeIf(e -> e.getValue().isExpired(System.currentTimeMillis(),
                    window.toMillis()));
        }
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket());
        return bucket.allow(System.currentTimeMillis(), limit, window.toMillis());
    }

    private static final class Bucket {
        private final java.util.ArrayDeque<Long> hits = new java.util.ArrayDeque<>();

        synchronized boolean allow(long now, int limit, long windowMs) {
            long cutoff = now - windowMs;
            while (!hits.isEmpty() && hits.peekFirst() < cutoff) {
                hits.pollFirst();
            }
            if (hits.size() >= limit) {
                return false;
            }
            hits.addLast(now);
            return true;
        }

        synchronized boolean isExpired(long now, long windowMs) {
            return hits.isEmpty() || (hits.peekLast() != null && hits.peekLast() < now - windowMs);
        }
    }
}
