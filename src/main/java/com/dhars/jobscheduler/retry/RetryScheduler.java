package com.dhars.jobscheduler.retry;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

public class RetryScheduler implements AutoCloseable {
    private final ScheduledExecutorService scheduler;

    public RetryScheduler(String threadName) {
        ThreadFactory tf = r -> {
            Thread t = new Thread(r);
            t.setName(threadName);
            t.setDaemon(true);
            return t;
        };
        this.scheduler = Executors.newSingleThreadScheduledExecutor(tf);
    }

    public void schedule(Runnable task, long delayMs) {
        scheduler.schedule(task, delayMs, TimeUnit.MILLISECONDS);
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
