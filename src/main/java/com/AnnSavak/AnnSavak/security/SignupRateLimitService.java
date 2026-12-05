
package com.AnnSavak.AnnSavak.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SignupRateLimitService {

    private static final int MAX_ATTEMPTS = 5;
    private static final long WINDOW_MINUTES = 60;
    private static final long BLOCK_HOURS = 1;

    private final ConcurrentHashMap<String, SignupData> attempts =
            new ConcurrentHashMap<>();

    public synchronized boolean isBlocked(String ipAddress) {

        Instant now = Instant.now();
        SignupData data = attempts.get(ipAddress);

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
        }

        return false;
    }

    public synchronized boolean recordAttempt(String ipAddress) {

        Instant now = Instant.now();
        SignupData data = attempts.get(ipAddress);

        if (data == null ||
                !now.isBefore(data.windowStart.plusSeconds(
                        WINDOW_MINUTES * 60))) {

            data = new SignupData(now);
            attempts.put(ipAddress, data);
        }

        data.attempts++;

        if (data.attempts >= MAX_ATTEMPTS) {

            data.blockedUntil =
                    now.plusSeconds(BLOCK_HOURS * 60 * 60);

            return true;
        }

        return false;
    }

    private static class SignupData {

        private int attempts;
        private final Instant windowStart;
        private Instant blockedUntil;

        private SignupData(Instant windowStart) {
            this.windowStart = windowStart;
            this.attempts = 0;
        }
    }
}
