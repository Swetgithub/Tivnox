package com.tivnox.server.identity;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.tivnox.server.shared.ApiException;

@Component
public class LoginRateLimiter {

    private final int maxAttempts;
    private final long windowSeconds;
    private final long delayMs;
    private final Map<String, Deque<Long>> failures = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${tivnox.rate-limit.login-max-attempts}") int maxAttempts,
            @Value("${tivnox.rate-limit.login-window-seconds}") long windowSeconds,
            @Value("${tivnox.rate-limit.progressive-delay-ms}") long delayMs) {
        this.maxAttempts = maxAttempts;
        this.windowSeconds = windowSeconds;
        this.delayMs = delayMs;
    }

    public void before(String ip, String email) {
        int worst = Math.max(count(key("ip", ip)), count(key("email", email)));
        if (worst >= maxAttempts) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts.");
        }
        if (delayMs > 0 && worst > 0) {
            try {
                Thread.sleep(Math.min(worst * delayMs, 2_000));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public void failure(String ip, String email) {
        long now = System.currentTimeMillis();
        push(key("ip", ip), now);
        push(key("email", email), now);
    }

    public void success(String email) {
        failures.remove(key("email", email));
    }

    public void reset() {
        failures.clear();
    }

    private int count(String key) {
        Deque<Long> deque = failures.get(key);
        if (deque == null) {
            return 0;
        }
        prune(deque, System.currentTimeMillis());
        return deque.size();
    }

    private void push(String key, long now) {
        Deque<Long> deque = failures.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (deque) {
            prune(deque, now);
            deque.addLast(now);
        }
    }

    private void prune(Deque<Long> deque, long now) {
        long cutoff = now - windowSeconds * 1000;
        while (!deque.isEmpty() && deque.peekFirst() < cutoff) {
            deque.removeFirst();
        }
    }

    private static String key(String kind, String value) {
        return kind + ":" + value.toLowerCase();
    }
}
