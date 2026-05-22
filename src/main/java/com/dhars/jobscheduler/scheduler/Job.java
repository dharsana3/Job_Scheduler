package com.dhars.jobscheduler.scheduler;

@FunctionalInterface
public interface Job {
    void execute() throws Exception;
}
