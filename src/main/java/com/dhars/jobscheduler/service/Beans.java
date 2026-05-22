package com.dhars.jobscheduler.service;

import com.dhars.jobscheduler.metrics.SchedulerMetrics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class Beans {
    @Bean
    public JobStateStore jobStateStore() {
        return new JobStateStore();
    }

    @Bean
    public SchedulerMetrics schedulerMetrics() {
        return new SchedulerMetrics();
    }
}
