package com.dhars.jobscheduler.model;

import java.time.Instant;

public record JobSnapshot(
        String id,
        String type,
        JobStatus status,
        int attemptsMade,
        int maxAttempts,
        Instant createdAt,
        Instant lastUpdatedAt,
        Instant nextAttemptAt,
        String lastError
) {
}
