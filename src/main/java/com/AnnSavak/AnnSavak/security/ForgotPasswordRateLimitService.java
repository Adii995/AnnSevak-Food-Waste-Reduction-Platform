
package com.AnnSavak.AnnSavak.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ForgotPasswordRateLimitService {

    private static final int IP_MAX_ATTEMPTS = 5;
    private static final long IP_WINDOW_SECONDS = 15 * 60;

    private static final int EMAIL_MAX_ATTEMPTS = 3;
    private static final long EMAIL_WINDOW_SECONDS = 60 * 60;

    private static final long EMAIL_COOLDOWN_SECONDS = 60;

    private final ConcurrentHashMap<String, RateData> ipAttempts =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, RateData> emailAttempts =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, Instant> lastEmailRequest =
            new ConcurrentHashMap<>();

    public synchronized boolean isAllowed(
            String ipAddress,
            String email) {

        Instant now = Instant.now();

        String normalizedEmail = email.trim().toLowerCase();

        // Check IP-based limit
        RateData ipData = ipAttempts.get(ipAddress);

        if (ipData != null) {

            if (now.isAfter(ipData.windowStart.plusSeconds(IP_WINDOW_SECONDS))) {
                ipAttempts.remove(ipAddress);
            } else if (ipData.attempts >= IP_MAX_ATTEMPTS) {
                return false;
            }
        }

        // Check email-based limit
        RateData emailData = emailAttempts.get(normalizedEmail);

        if (emailData != null) {

            if (now.isAfter(emailData.windowStart.plusSeconds(EMAIL_WINDOW_SECONDS))) {
                emailAttempts.remove(normalizedEmail);
                lastEmailRequest.remove(normalizedEmail);
            } else if (emailData.attempts >= EMAIL_MAX_ATTEMPTS) {
                return false;
            }
        }

        // Check email cooldown
        Instant lastRequest = lastEmailRequest.get(normalizedEmail);

        if (lastRequest != null &&
                now.isBefore(lastRequest.plusSeconds(EMAIL_COOLDOWN_SECONDS))) {
            return false;
        }

        // Record IP attempt
        ipAttempts.compute(ipAddress, (key, data) -> {

            if (data == null ||
                    now.isAfter(data.windowStart.plusSeconds(IP_WINDOW_SECONDS))) {

                return new RateData(now);
            }

            data.attempts++;
            return data;
        });

        // Record email attempt
        emailAttempts.compute(normalizedEmail, (key, data) -> {

            if (data == null ||
                    now.isAfter(data.windowStart.plusSeconds(EMAIL_WINDOW_SECONDS))) {

                return new RateData(now);
            }

            data.attempts++;
            return data;
        });

        lastEmailRequest.put(normalizedEmail, now);

        return true;
    }

    private static class RateData {

        private int attempts = 1;
        private final Instant windowStart;

        private RateData(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }
}
