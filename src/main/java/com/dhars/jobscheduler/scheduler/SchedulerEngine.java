package com.dhars.jobscheduler.scheduler;

import com.dhars.jobscheduler.config.AppProperties;
import com.dhars.jobscheduler.metrics.SchedulerMetrics;
import com.dhars.jobscheduler.queue.JobQueue;
import com.dhars.jobscheduler.retry.ExponentialBackoff;
import com.dhars.jobscheduler.service.JobStateStore;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

@Component
public class SchedulerEngine {
    private final InMemoryJobScheduler scheduler;

    public SchedulerEngine(AppProperties props, JobStateStore store, SchedulerMetrics metrics) {
        JobQueue queue = new JobQueue(props.getScheduler().getQueueCapacity());
        ExponentialBackoff backoff = new ExponentialBackoff(
                props.getRetry().getBaseDelayMs(),
                props.getRetry().getMultiplier(),
                props.getRetry().getMaxDelayMs()
        );
        this.scheduler = new InMemoryJobScheduler(
                queue,
                store,
                metrics,
                backoff,
                props.getScheduler().getWorkers()
        );
    }

    @PostConstruct
    public void start() {
        scheduler.start();
    }

    @PreDestroy
    public void stop() {
        scheduler.close();
    }

    public InMemoryJobScheduler scheduler() {
        return scheduler;
    }
}
