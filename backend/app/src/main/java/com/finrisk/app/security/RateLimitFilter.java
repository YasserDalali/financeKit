package com.finrisk.app.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fixed one-minute windows: 10 requests per IP on /auth, 120 per token (or IP) elsewhere.
 * ponytail: per instance and in memory, fine for one Render instance; move to Postgres or Redis if it scales out.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private volatile long window = System.currentTimeMillis() / 60_000;
    private final ObjectMapper json;
    private final int perMinute;

    public RateLimitFilter(ObjectMapper json, @org.springframework.beans.factory.annotation.Value("${finrisk.rate-limit-per-minute:120}") int perMinute) {
        this.json = json;
        this.perMinute = perMinute;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        long now = System.currentTimeMillis() / 60_000;
        if (now != window) { counts.clear(); window = now; }
        boolean auth = req.getRequestURI().startsWith("/api/v1/auth/");
        String header = req.getHeader("Authorization");
        String key = auth || header == null ? "ip:" + req.getRemoteAddr() + (auth ? ":auth" : "") : "tok:" + header.hashCode();
        int limit = auth ? Math.max(10, perMinute / 12) : perMinute;
        if (counts.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet() > limit) {
            res.setHeader("Retry-After", String.valueOf(60 - (System.currentTimeMillis() / 1000) % 60));
            SecurityConfig.write(res, json, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests");
            return;
        }
        chain.doFilter(req, res);
    }
}
