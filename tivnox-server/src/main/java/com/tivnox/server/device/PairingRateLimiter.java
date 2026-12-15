package com.tivnox.server.device;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.tivnox.server.shared.ApiException;

@Component
public class PairingRateLimiter {

    private final int wrongAttempts;
    private final long windowMillis;
    private final int createMax;
    private final long pollMinIntervalMs;
    private final int socketMaxPerMinute;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final Map<String, Long> lastPoll = new ConcurrentHashMap<>();

    public PairingRateLimiter(
            @Value("${tivnox.pairing.wrong-attempts}") int wrongAttempts,
            @Value("${tivnox.pairing.window-seconds}") long windowSeconds,
            @Value("${tivnox.pairing.create-max-per-window}") int createMax,
            @Value("${tivnox.pairing.poll-min-interval-ms}") long pollMinIntervalMs,
            @Value("${tivnox.device.ws-connect-max-per-minute}") int socketMaxPerMinute) {
        this.wrongAttempts = wrongAttempts;
        this.windowMillis = windowSeconds * 1000;
        this.createMax = createMax;
        this.pollMinIntervalMs = pollMinIntervalMs;
        this.socketMaxPerMinute = socketMaxPerMinute;
    }

    public void reset() {
        hits.clear();
        lastPoll.clear();
    }

    public void beforeCreate(String ip) {
        if (count("create:" + ip, windowMillis) >= createMax) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts.");
        }
    }

    public void created(String ip) {
        push("create:" + ip);
    }

    public void beforeWrongCode(UUID ownerId, String ip) {
        if (count("owner:" + ownerId, windowMillis) >= wrongAttempts || count("ip:" + ip, windowMillis) >= wrongAttempts) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts.");
        }
    }

    public void wrongCode(UUID ownerId, String ip) {
        push("owner:" + ownerId);
        push("ip:" + ip);
    }

    public void beforePoll(UUID pairingId) {
        if (pollMinIntervalMs <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        Long previous = lastPoll.put(pairingId.toString(), now);
        if (previous != null && now - previous < pollMinIntervalMs) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts.");
        }
    }

    public void beforeSocket(String ip) {
        if (count("ws:" + ip, 60_000) >= socketMaxPerMinute) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts.");
        }
        push("ws:" + ip);
    }

    private int count(String key, long window) {
        Deque<Long> deque = hits.get(key);
        if (deque == null) {
            return 0;
        }
        long cutoff = System.currentTimeMillis() - window;
        synchronized (deque) {
            while (!deque.isEmpty() && deque.peekFirst() < cutoff) {
                deque.removeFirst();
            }
            return deque.size();
        }
    }

    private void push(String key) {
        Deque<Long> deque = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addLast(System.currentTimeMillis());
        }
    }
}
