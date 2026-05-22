package com.dhars.jobscheduler.retry;

public class ExponentialBackoff {
    private final long baseDelayMs;
    private final double multiplier;
    private final long maxDelayMs;

    public ExponentialBackoff(long baseDelayMs, double multiplier, long maxDelayMs) {
        if (baseDelayMs < 0) throw new IllegalArgumentException("baseDelayMs must be >= 0");
        if (multiplier < 1.0) throw new IllegalArgumentException("multiplier must be >= 1.0");
        if (maxDelayMs < 0) throw new IllegalArgumentException("maxDelayMs must be >= 0");
        this.baseDelayMs = baseDelayMs;
        this.multiplier = multiplier;
        this.maxDelayMs = maxDelayMs;
    }

    /**
     * attemptNumber is 1-based (first attempt = 1).
     * For retry delay we use the *next* attempt number as an input, e.g. retrying attempt 2 gets baseDelay*multiplier^(2-1).
     */
    public long delayMsForAttempt(int attemptNumber) {
        if (attemptNumber <= 1) return 0;
        double raw = baseDelayMs * Math.pow(multiplier, attemptNumber - 2);
        long asLong = (long) raw;
        if (asLong < 0) return maxDelayMs;
        return Math.min(asLong, maxDelayMs);
    }
}
