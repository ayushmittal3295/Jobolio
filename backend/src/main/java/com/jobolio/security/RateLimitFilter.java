package com.jobolio.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private static final long WINDOW_MS = 60_000L;
    private static final int AUTH_LIMIT_PER_MIN = 30;
    private static final int AI_LIMIT_PER_MIN = 40;
    private static final int EVICT_THRESHOLD = 500;

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        int limit = 0;
        String bucket = null;
        if (path.startsWith("/api/v1/auth/")) {
            limit = AUTH_LIMIT_PER_MIN;
            bucket = "auth";
        } else if (
            path.startsWith("/api/v1/assistant/")
                || path.startsWith("/api/v1/jobs/match")
                || path.startsWith("/api/v1/jobs/security-check")
                || path.startsWith("/api/v1/interviews/extract-debrief")
        ) {
            limit = AI_LIMIT_PER_MIN;
            bucket = "ai";
        }

        if (limit > 0) {
            long now = System.currentTimeMillis();
            if (counters.size() > EVICT_THRESHOLD) {
                counters.entrySet().removeIf(entry -> now - entry.getValue().windowStart > WINDOW_MS);
            }

            String key = resolveClientIp(request) + ":" + bucket;
            WindowCounter counter = counters.compute(key, (k, existing) -> {
                if (existing == null || now - existing.windowStart > WINDOW_MS) {
                    return new WindowCounter(now);
                }
                return existing;
            });

            int used = counter.count.incrementAndGet();
            int remaining = Math.max(0, limit - used);
            response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

            if (used > limit) {
                long retryAfterSec = Math.max(1L, (WINDOW_MS - (now - counter.windowStart) + 999L) / 1000L);
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setHeader("Retry-After", String.valueOf(retryAfterSec));
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write(
                    "{\"timestamp\":\"" + Instant.now() + "\",\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Rate limit exceeded. Please try again shortly.\"}"
                );
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static class WindowCounter {
        final long windowStart;
        final AtomicInteger count = new AtomicInteger(0);

        WindowCounter(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
