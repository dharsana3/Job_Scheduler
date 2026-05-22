package com.dhars.jobscheduler.controller.dto;

import com.dhars.jobscheduler.model.JobType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class SubmitJobRequest {
    @NotNull
    private JobType type;

    @Min(1)
    @Max(20)
    private int maxAttempts = 5;

    @Min(0)
    @Max(20)
    private int failuresBeforeSuccess = 0;

    @Min(0)
    @Max(10000)
    private long workMs = 0;

    public JobType getType() {
        return type;
    }

    public void setType(JobType type) {
        this.type = type;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public int getFailuresBeforeSuccess() {
        return failuresBeforeSuccess;
    }

    public void setFailuresBeforeSuccess(int failuresBeforeSuccess) {
        this.failuresBeforeSuccess = failuresBeforeSuccess;
    }

    public long getWorkMs() {
        return workMs;
    }

    public void setWorkMs(long workMs) {
        this.workMs = workMs;
    }
}
