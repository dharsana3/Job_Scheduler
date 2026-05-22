package com.dhars.jobscheduler.queue;

import com.dhars.jobscheduler.scheduler.JobEnvelope;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

public class JobQueue {
    private final BlockingQueue<JobEnvelope> queue;

    public JobQueue(int capacity) {
        this.queue = new ArrayBlockingQueue<>(capacity);
    }

    public boolean offer(JobEnvelope envelope, long timeoutMs) throws InterruptedException {
        return queue.offer(envelope, timeoutMs, TimeUnit.MILLISECONDS);
    }

    public void put(JobEnvelope envelope) throws InterruptedException {
        queue.put(envelope);
    }

    public JobEnvelope take() throws InterruptedException {
        return queue.take();
    }

    public int size() {
        return queue.size();
    }
}
