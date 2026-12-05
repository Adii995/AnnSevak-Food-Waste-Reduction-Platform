
package com.AnnSavak.AnnSavak.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginRateLimitService {

    private static final int MAX_FAILED_ATTEMPTS = 10;
    private static final long WINDOW_MINUTES = 15;
    private static final long BLOCK_MINUTES = 120;

    private final ConcurrentHashMap<String, AttemptData> attempts =
            new ConcurrentHashMap<>();

    public synchronized boolean isBlocked(String ipAddress) {

        Instant now = Instant.now();
        AttemptData data = attempts.get(ipAddress);

        if (data == null) {
            return false;
        }

        if (data.blockedUntil != null) {

            if (now.isBefore(data.blockedUntil)) {
                return true;
            }

            attempts.remove(ipAddress);
            return false;
        }

        if (!now.isBefore(
                data.windowStart.plusSeconds(WINDOW_MINUTES * 60))) {

            attempts.remove(ipAddress);
            return false;
        }

        return false;
    }

    public synchronized boolean recordFailedAttempt(String ipAddress) {

        Instant now = Instant.now();

        AttemptData data = attempts.get(ipAddress);

        if (data == null ||
                !now.isBefore(data.windowStart.plusSeconds(
                        WINDOW_MINUTES * 60))) {

            data = new AttemptData(now);
            attempts.put(ipAddress, data);
        }

        data.failedAttempts++;

        if (data.failedAttempts >= MAX_FAILED_ATTEMPTS) {

            data.blockedUntil =
                    now.plusSeconds(BLOCK_MINUTES * 60);

            return true;
        }

        return false;
    }

    public synchronized void resetAttempts(String ipAddress) {
        attempts.remove(ipAddress);
    }

    private static class AttemptData {

        private int failedAttempts;
        private final Instant windowStart;
        private Instant blockedUntil;

        private AttemptData(Instant windowStart) {
            this.windowStart = windowStart;
            this.failedAttempts = 0;
        }
    }
}
