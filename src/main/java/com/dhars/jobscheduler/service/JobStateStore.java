package com.dhars.jobscheduler.service;

import com.dhars.jobscheduler.model.JobSnapshot;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class JobStateStore {
    private final ConcurrentHashMap<String, JobState> byId = new ConcurrentHashMap<>();

    public void put(JobState state) {
        byId.put(state.id(), state);
    }

    public Optional<JobState> get(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    public JobSnapshot snapshot(String id) {
        JobState state = byId.get(id);
        if (state == null) return null;
        return state.snapshot();
    }

    public Map<String, JobState> unsafeAll() {
        return byId;
    }
}
