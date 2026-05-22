package com.dhars.jobscheduler.model;

public enum JobStatus {
    QUEUED,
    RUNNING,
    RETRY_SCHEDULED,
    SUCCEEDED,
    DEAD_LETTERED
}
