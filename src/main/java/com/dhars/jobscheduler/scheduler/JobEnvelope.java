package com.dhars.jobscheduler.scheduler;

import com.dhars.jobscheduler.model.JobType;

public record JobEnvelope(
        String jobId,
        JobType type,
        Job job,
        int attemptNumber,
        int maxAttempts
) {
}
