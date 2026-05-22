package com.dhars.jobscheduler.service;

import com.dhars.jobscheduler.demo.DemoJobFactory;
import com.dhars.jobscheduler.metrics.MetricsSnapshot;
import com.dhars.jobscheduler.metrics.SchedulerMetrics;
import com.dhars.jobscheduler.model.JobSnapshot;
import com.dhars.jobscheduler.model.JobType;
import com.dhars.jobscheduler.scheduler.Job;
import com.dhars.jobscheduler.scheduler.JobEnvelope;
import com.dhars.jobscheduler.scheduler.SchedulerEngine;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class JobService {
    private final JobStateStore store;
    private final SchedulerEngine engine;
    private final SchedulerMetrics metrics;

    public JobService(JobStateStore store, SchedulerEngine engine, SchedulerMetrics metrics) {
        this.store = store;
        this.engine = engine;
        this.metrics = metrics;
    }

    public JobSnapshot submit(JobType type, int maxAttempts, int failuresBeforeSuccess, long workMs) throws InterruptedException {
        String id = UUID.randomUUID().toString();

        Job job = DemoJobFactory.create(type, failuresBeforeSuccess, workMs);
        JobState state = new JobState(id, type, maxAttempts, Instant.now());
        store.put(state);

        JobEnvelope env = new JobEnvelope(id, type, job, 1, maxAttempts);
        boolean accepted = engine.scheduler().submit(env, 200);
        if (!accepted) {
            state.markDeadLettered("Queue is full (rejected at submission)");
            engine.scheduler().deadLetterIds().add(id);
            metrics.incDeadLettered();
        }
        return state.snapshot();
    }

    public JobSnapshot status(String id) {
        return store.snapshot(id);
    }

    public MetricsSnapshot metrics() {
        return new MetricsSnapshot(metrics.succeeded(), metrics.deadLettered());
    }
}
