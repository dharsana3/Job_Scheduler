package com.dhars.jobscheduler.controller;

import com.dhars.jobscheduler.controller.dto.SubmitJobRequest;
import com.dhars.jobscheduler.metrics.MetricsSnapshot;
import com.dhars.jobscheduler.model.JobSnapshot;
import com.dhars.jobscheduler.service.JobService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping
public class JobController {
    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping("/jobs")
    public ResponseEntity<JobSnapshot> submit(@Valid @RequestBody SubmitJobRequest req) throws InterruptedException {
        JobSnapshot snapshot = jobService.submit(
                req.getType(),
                req.getMaxAttempts(),
                req.getFailuresBeforeSuccess(),
                req.getWorkMs()
        );
        return ResponseEntity.ok(snapshot);
    }

    @GetMapping("/jobs/{id}")
    public ResponseEntity<JobSnapshot> status(@PathVariable String id) {
        JobSnapshot snapshot = jobService.status(id);
        if (snapshot == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(snapshot);
    }

    @GetMapping("/metrics")
    public MetricsSnapshot metrics() {
        return jobService.metrics();
    }
}
