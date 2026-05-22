package com.dhars.jobscheduler.scheduler;

import com.dhars.jobscheduler.metrics.SchedulerMetrics;
import com.dhars.jobscheduler.model.JobStatus;
import com.dhars.jobscheduler.queue.JobQueue;
import com.dhars.jobscheduler.retry.ExponentialBackoff;
import com.dhars.jobscheduler.retry.RetryScheduler;
import com.dhars.jobscheduler.service.JobState;
import com.dhars.jobscheduler.service.JobStateStore;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public class InMemoryJobScheduler implements AutoCloseable {
    private final JobQueue queue;
    private final JobStateStore store;
    private final SchedulerMetrics metrics;
    private final ExponentialBackoff backoff;

    private final ExecutorService workerPool;
    private final RetryScheduler retryScheduler;
    private final ConcurrentLinkedQueue<String> deadLetterIds = new ConcurrentLinkedQueue<>();

    private volatile boolean running = false;
    private Thread dispatcherThread;

    public InMemoryJobScheduler(
            JobQueue queue,
            JobStateStore store,
            SchedulerMetrics metrics,
            ExponentialBackoff backoff,
            int workers
    ) {
        this.queue = Objects.requireNonNull(queue);
        this.store = Objects.requireNonNull(store);
        this.metrics = Objects.requireNonNull(metrics);
        this.backoff = Objects.requireNonNull(backoff);
        this.retryScheduler = new RetryScheduler("retry-scheduler");

        ThreadFactory tf = r -> {
            Thread t = new Thread(r);
            t.setName("job-worker");
            t.setDaemon(true);
            return t;
        };
        this.workerPool = Executors.newFixedThreadPool(workers, tf);
    }

    public void start() {
        if (running) return;
        running = true;
        dispatcherThread = new Thread(this::dispatchLoop);
        dispatcherThread.setName("job-dispatcher");
        dispatcherThread.setDaemon(true);
        dispatcherThread.start();
    }

    public boolean submit(JobEnvelope envelope, long timeoutMs) throws InterruptedException {
        JobState state = store.get(envelope.jobId()).orElse(null);
        if (state != null) {
            state.markQueued();
        }
        return queue.offer(envelope, timeoutMs);
    }

    public ConcurrentLinkedQueue<String> deadLetterIds() {
        return deadLetterIds;
    }

    private void dispatchLoop() {
        while (running) {
            try {
                JobEnvelope envelope = queue.take();
                workerPool.submit(() -> runOnce(envelope));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void runOnce(JobEnvelope envelope) {
        JobState state = store.get(envelope.jobId()).orElse(null);
        if (state == null) return;

        int attempt = state.incAttemptsAndGet();
        state.markRunning();

        try {
            envelope.job().execute();
            state.markSucceeded();
            metrics.incSucceeded();
        } catch (Exception ex) {
            String err = ex.getClass().getSimpleName() + ": " + ex.getMessage();
            if (attempt < envelope.maxAttempts()) {
                int nextAttemptNumber = attempt + 1;
                long delayMs = backoff.delayMsForAttempt(nextAttemptNumber);
                Instant nextAt = Instant.now().plusMillis(delayMs);
                state.markRetryScheduled(nextAt, err);

                JobEnvelope next = new JobEnvelope(
                        envelope.jobId(),
                        envelope.type(),
                        envelope.job(),
                        nextAttemptNumber,
                        envelope.maxAttempts()
                );

                retryScheduler.schedule(() -> {
                    try {
                        queue.put(next);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }, delayMs);
            } else {
                state.markDeadLettered(err);
                deadLetterIds.add(envelope.jobId());
                metrics.incDeadLettered();
            }
        }
    }

    @Override
    public void close() {
        running = false;
        if (dispatcherThread != null) dispatcherThread.interrupt();
        workerPool.shutdownNow();
        retryScheduler.close();
    }
}
