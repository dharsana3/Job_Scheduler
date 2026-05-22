package com.dhars.jobscheduler.service;

import com.dhars.jobscheduler.model.JobStatus;
import com.dhars.jobscheduler.model.JobSnapshot;
import com.dhars.jobscheduler.model.JobType;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mutable state for a job, stored in-memory.
 * Updates are synchronized to keep multi-field changes consistent.
 */
public class JobState {
    private final String id;
    private final JobType type;
    private final int maxAttempts;
    private final Instant createdAt;

    private final AtomicInteger attemptsMade = new AtomicInteger(0);

    private JobStatus status = JobStatus.QUEUED;
    private Instant lastUpdatedAt = Instant.now();
    private Instant nextAttemptAt;
    private String lastError;

    public JobState(String id, JobType type, int maxAttempts, Instant createdAt) {
        this.id = id;
        this.type = type;
        this.maxAttempts = maxAttempts;
        this.createdAt = createdAt;
    }

    public String id() {
        return id;
    }

    public JobType type() {
        return type;
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    public int incAttemptsAndGet() {
        return attemptsMade.incrementAndGet();
    }

    public int attemptsMade() {
        return attemptsMade.get();
    }

    public synchronized void markQueued() {
        status = JobStatus.QUEUED;
        lastUpdatedAt = Instant.now();
        nextAttemptAt = null;
        lastError = null;
    }

    public synchronized void markRunning() {
        status = JobStatus.RUNNING;
        lastUpdatedAt = Instant.now();
        nextAttemptAt = null;
    }

    public synchronized void markRetryScheduled(Instant nextAttemptAt, String lastError) {
        status = JobStatus.RETRY_SCHEDULED;
        lastUpdatedAt = Instant.now();
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = lastError;
    }

    public synchronized void markSucceeded() {
        status = JobStatus.SUCCEEDED;
        lastUpdatedAt = Instant.now();
        nextAttemptAt = null;
        lastError = null;
    }

    public synchronized void markDeadLettered(String lastError) {
        status = JobStatus.DEAD_LETTERED;
        lastUpdatedAt = Instant.now();
        nextAttemptAt = null;
        this.lastError = lastError;
    }

    public synchronized JobSnapshot snapshot() {
        return new JobSnapshot(
                id,
                type.name(),
                status,
                attemptsMade.get(),
                maxAttempts,
                createdAt,
                lastUpdatedAt,
                nextAttemptAt,
                lastError
        );
    }
}
