package com.dhars.jobscheduler.metrics;

import java.util.concurrent.atomic.AtomicLong;

public class SchedulerMetrics {
    private final AtomicLong succeeded = new AtomicLong();
    private final AtomicLong deadLettered = new AtomicLong();

    public void incSucceeded() {
        succeeded.incrementAndGet();
    }

    public void incDeadLettered() {
        deadLettered.incrementAndGet();
    }

    public long succeeded() {
        return succeeded.get();
    }

    public long deadLettered() {
        return deadLettered.get();
    }
}
