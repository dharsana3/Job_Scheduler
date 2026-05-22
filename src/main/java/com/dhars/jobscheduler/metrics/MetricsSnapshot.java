package com.dhars.jobscheduler.metrics;

public record MetricsSnapshot(long succeeded, long deadLettered) {
}
