package com.dhars.jobscheduler.demo;

import com.dhars.jobscheduler.model.JobType;
import com.dhars.jobscheduler.scheduler.Job;

import java.util.concurrent.atomic.AtomicInteger;

public class DemoJobFactory {
    private DemoJobFactory() {
    }

    public static Job create(JobType type, int failuresBeforeSuccess, long workMs) {
        return switch (type) {
            case ECHO -> echoJob(workMs);
            case ALWAYS_FAIL -> alwaysFailJob(workMs);
            case FLAKY -> flakyJob(failuresBeforeSuccess, workMs);
        };
    }

    private static Job echoJob(long workMs) {
        return () -> {
            if (workMs > 0) Thread.sleep(workMs);
        };
    }

    private static Job alwaysFailJob(long workMs) {
        return () -> {
            if (workMs > 0) Thread.sleep(workMs);
            throw new RuntimeException("Demo failure: ALWAYS_FAIL");
        };
    }

    private static Job flakyJob(int failuresBeforeSuccess, long workMs) {
        AtomicInteger failuresLeft = new AtomicInteger(Math.max(0, failuresBeforeSuccess));
        return () -> {
            if (workMs > 0) Thread.sleep(workMs);
            int left = failuresLeft.getAndDecrement();
            if (left > 0) {
                throw new RuntimeException("Demo failure: FLAKY (failures left after this: " + (left - 1) + ")");
            }
        };
    }
}
