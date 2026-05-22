# Multithreaded Job Scheduler + Retry Engine (Core Java + Spring Boot)

This project is a **simple, realistic** backend system that accepts jobs via REST, runs them **asynchronously** using **Core Java concurrency**, retries failures with **exponential backoff**, and moves permanently failed jobs to a **dead-letter** state.

The goal is interview-ready understanding of:
- Multithreading fundamentals
- `ExecutorService` thread pools
- `BlockingQueue` and producer–consumer
- Retry mechanisms + backoff
- Thread safety (race conditions, visibility, atomicity)
- How Spring Boot REST APIs connect to core concurrency code

---

## How to run

```bash
mvn -DskipTests spring-boot:run
```

App runs on `http://localhost:8080`.

---

## API demo (copy/paste)

### Submit a job

`POST /jobs`

Use PowerShell (Windows-friendly):

```powershell
# A flaky job that fails twice then succeeds (so you can see retry behavior)
Invoke-RestMethod -Method Post -Uri http://localhost:8080/jobs -ContentType 'application/json' -Body (@{
  type = 'FLAKY'
  maxAttempts = 5
  failuresBeforeSuccess = 2
  workMs = 100
} | ConvertTo-Json)
```

Try a job that always fails (so you can see dead-letter behavior):

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/jobs -ContentType 'application/json' -Body (@{
  type = 'ALWAYS_FAIL'
  maxAttempts = 3
  workMs = 50
} | ConvertTo-Json)
```

### Job status

`GET /jobs/{id}`

```powershell
Invoke-RestMethod http://localhost:8080/jobs/<PASTE_JOB_ID>
```

### Metrics

`GET /metrics`

```powershell
Invoke-RestMethod http://localhost:8080/metrics
```

---

## Architecture (minimal, layered)

The structure is intentionally small and separated by concern:

- **Controller (REST)**: HTTP in/out only
  - `controller/JobController`
  - `controller/dto/SubmitJobRequest`
- **Service (business orchestration)**: creates jobs, creates job state, submits to scheduler, reads status/metrics
  - `service/JobService`
  - `service/JobStateStore`, `service/JobState`
- **Core scheduler (concurrency engine)**: queue + dispatcher thread + worker pool + retry scheduling + dead-letter handling
  - `queue/JobQueue`
  - `scheduler/InMemoryJobScheduler`, `scheduler/JobEnvelope`, `scheduler/Job`
  - `retry/RetryScheduler`, `retry/ExponentialBackoff`
- **Model & metrics**: simple immutable DTOs and thread-safe counters
  - `model/JobSnapshot`, `model/JobStatus`, `model/JobType`
  - `metrics/SchedulerMetrics`, `metrics/MetricsSnapshot`

---

## End-to-end flow (REST → Queue → Workers → Retry → Dead-letter → Metrics)

This is the exact sequence you should be able to explain in interviews.

### 1) REST request creates a job

- Client calls `POST /jobs`.
- Spring maps JSON into `SubmitJobRequest`.
- `JobController.submit()` calls `JobService.submit(...)`.
- `JobService` creates:
  - a **job id** (`UUID`)
  - a **JobState** object (in-memory status)
  - a **Job** implementation (demo jobs from `DemoJobFactory`)
  - a **JobEnvelope** containing the job + metadata

**Thread context**: this all happens on a Tomcat request thread (e.g. `nio-8080-exec-*`).

### 2) Job enters the queue (producer side)

- `JobService` calls `InMemoryJobScheduler.submit(envelope, timeoutMs)`.
- Scheduler calls `JobQueue.offer(...)` which uses an `ArrayBlockingQueue` internally.
- If the queue is full and can’t accept within timeout, the job is immediately marked `DEAD_LETTERED` (simple “rejected at submission” path).

**Why BlockingQueue**: it’s the classic **producer–consumer** primitive:
- producers (REST requests) enqueue work
- consumers (dispatcher/worker threads) dequeue work

### 3) Dispatcher thread picks jobs and hands them to worker pool

When the app starts:
- Spring creates `SchedulerEngine`
- `@PostConstruct` starts the scheduler
- Scheduler starts a single **dispatcher thread** (`job-dispatcher`)

Dispatcher loop:
- blocks on `queue.take()` (waits efficiently)
- for each envelope, submits work to the **fixed worker pool** (`ExecutorService`)

**Thread interaction**:
- Only the dispatcher thread calls `take()`
- Multiple worker threads run concurrently

### 4) Worker executes the job (consumer side)

Inside a worker thread:
- Update job state to `RUNNING`
- Increment attempts (atomically)
- Execute the job: `Job.execute()`

Success path:
- Mark `SUCCEEDED`
- Increment success metric (`AtomicLong`)

### 5) Failure triggers retry with exponential backoff

If job execution throws:
- Scheduler checks if there are attempts remaining
- If yes:
  - compute delay using `ExponentialBackoff`
  - mark state as `RETRY_SCHEDULED` and set `nextAttemptAt`
  - use `RetryScheduler` (`ScheduledExecutorService`) to re-enqueue the job after delay

**Important**: the job is not retried by sleeping the worker thread.
- Worker thread finishes quickly (good for throughput)
- Retry is scheduled separately, then pushed back into the queue

### 6) When job goes to dead-letter

If attempts are exhausted:
- mark `DEAD_LETTERED`
- record the final error message
- increment dead-letter metric

This project models “dead-letter queue” as:
- an in-memory “dead-lettered status” (`JobStatus.DEAD_LETTERED`)
- plus a `deadLetterIds` list kept in the scheduler (for demonstration)

### 7) Metrics updated safely

`SchedulerMetrics` uses `AtomicLong` so increments are thread-safe even with many workers:
- success increments happen from worker threads
- dead-letter increments happen from worker threads (and also submission rejection path)

### 8) Job status reads are safe

`GET /jobs/{id}`:
- reads from `ConcurrentHashMap` store
- returns an immutable `JobSnapshot`

`JobState.snapshot()` is synchronized to avoid “torn reads” (e.g., status updated but timestamps not updated yet).

---

## Class-by-class teaching notes (why / how / threads / pitfalls)

Below, each module explains:
1) **Why it exists**
2) **What problem it solves**
3) **How it works internally**
4) **How threads interact**
5) **Common pitfalls**

### `com.dhars.jobscheduler.controller.JobController`

- **Why**: REST entrypoint.
- **Problem**: Convert HTTP calls into service calls.
- **How**: Validates request (`@Valid`), delegates to `JobService`, returns DTOs.
- **Threads**: runs on Tomcat request threads.
- **Pitfalls**:
  - doing heavy work in controller (don’t)
  - blocking request threads with long job execution (we avoid by enqueueing)

### `controller.dto.SubmitJobRequest`

- **Why**: input contract for `POST /jobs`.
- **Problem**: validation + clear request schema.
- **How**: Jackson maps JSON → fields; Bean Validation enforces constraints.
- **Threads**: request thread only.
- **Pitfalls**:
  - missing validation → runtime surprises
  - “stringly typed” job types → we use `JobType` enum

### `service.JobService`

- **Why**: service layer orchestration.
- **Problem**: single place that “creates job + state + envelope” and talks to scheduler/store/metrics.
- **How**:
  - creates job id
  - stores `JobState`
  - creates `JobEnvelope`
  - submits to scheduler
- **Threads**:
  - submit path: request thread
  - state updates later: worker/retry threads
- **Pitfalls**:
  - forgetting to store state before scheduling → you lose status visibility
  - assuming submission always succeeds (queue full is real)

### `service.JobStateStore`

- **Why**: in-memory persistence.
- **Problem**: job status lookup by id without a DB.
- **How**: `ConcurrentHashMap<String, JobState>`.
- **Threads**: read/write from request threads and worker threads concurrently.
- **Pitfalls**:
  - using `HashMap` (not thread-safe) → data races/corruption
  - iterating and mutating without care (we keep operations simple)

### `service.JobState`

- **Why**: mutable job lifecycle state.
- **Problem**: store status + attempts + timestamps in one place.
- **How**:
  - attempts uses `AtomicInteger` (safe increments)
  - multi-field updates are done with `synchronized` methods (consistent snapshots)
- **Threads**: updated by worker threads (and possibly submission thread initially).
- **Pitfalls**:
  - race conditions if you update multiple fields without synchronization
  - visibility issues if fields aren’t volatile/guarded (we guard updates and reads with `synchronized`)

### `queue.JobQueue`

- **Why**: single abstraction around `BlockingQueue`.
- **Problem**: producer–consumer buffering with backpressure.
- **How**: wraps `ArrayBlockingQueue`:
  - `offer(timeout)` for bounded waiting on submission
  - `take()` for blocking consumers
- **Threads**:
  - producers: request threads
  - consumer: dispatcher thread
- **Pitfalls**:
  - unbounded queues hide overload; bounded queue forces you to think about backpressure
  - using `add()` instead of `offer()` can throw on full

### `scheduler.Job` and `scheduler.JobEnvelope`

- **Why**:
  - `Job`: the unit of work (the “business” action)
  - `JobEnvelope`: metadata wrapper (id/type/attempts)
- **Problem**: keep core engine generic: it runs `job.execute()` and uses envelope metadata for retry logic.
- **Threads**: `Job.execute()` runs on worker threads.
- **Pitfalls**:
  - capturing mutable state inside Job without synchronization (demo uses `AtomicInteger` for flaky job)

### `scheduler.InMemoryJobScheduler`

- **Why**: the concurrency engine.
- **Problem**: execute jobs asynchronously, retry failures, dead-letter permanently failed jobs.
- **How (internals)**:
  - starts a dispatcher loop thread: `queue.take()` → `workerPool.submit(...)`
  - worker runs `runOnce()`:
    - mark state RUNNING
    - execute job
    - on success: mark SUCCEEDED + metric++
    - on failure:
      - if attempts remain: compute backoff delay, mark RETRY_SCHEDULED, schedule re-enqueue
      - else: mark DEAD_LETTERED + metric++
- **Threads**:
  - dispatcher thread: single consumer of queue
  - worker pool: N workers in parallel
  - retry scheduler: 1 scheduler thread that re-enqueues later
- **Pitfalls**:
  - calling `Thread.sleep()` in workers for backoff (wastes worker threads) → we avoid
  - forgetting to handle `InterruptedException` correctly → we re-interrupt and exit loops
  - using too many threads (we keep it fixed + small)

### `retry.RetryScheduler`

- **Why**: schedule retries without blocking workers.
- **Problem**: “run this later” primitive.
- **How**: `ScheduledExecutorService` single thread, daemon thread.
- **Threads**: the scheduled task runs on the scheduler thread, then enqueues back to `JobQueue`.
- **Pitfalls**:
  - leaking scheduler threads (we close on shutdown)
  - scheduling too many tasks if you have infinite retries (we have max attempts)

### `retry.ExponentialBackoff`

- **Why**: predictable increasing delay between retries.
- **Problem**: avoid immediate hammering when failures happen.
- **How**: \(delay = base \times multiplier^{k}\), capped by `maxDelayMs`.
- **Threads**: pure calculation (thread-safe).
- **Pitfalls**:
  - overflow/huge delay (we cap)
  - jitter is often needed in real systems (we intentionally keep it simple)

### `metrics.SchedulerMetrics` and `metrics.MetricsSnapshot`

- **Why**: minimal counters for success/dead-letter.
- **Problem**: safely update counts from many threads.
- **How**: `AtomicLong.incrementAndGet()`.
- **Threads**: updated from worker threads; read from request threads.
- **Pitfalls**:
  - using `long` without synchronization (lost increments)

### `scheduler.SchedulerEngine` and `config.AppProperties`

- **Why**: clean integration point between Spring Boot lifecycle and the core scheduler.
- **Problem**: start the scheduler automatically on app startup, stop it cleanly.
- **How**:
  - `@PostConstruct` → `scheduler.start()`
  - `@PreDestroy` → `scheduler.close()`
  - `AppProperties` reads `application.yml` for workers/queue/backoff settings
- **Threads**: start/stop on Spring lifecycle thread; engine then owns its threads.
- **Pitfalls**:
  - starting threads too early (before beans exist)
  - not stopping threads on shutdown → JVM hangs (daemon threads help, but we also close)

---

## Key concepts (what interviewers expect you to say)

### `ExecutorService` (fixed thread pool)

- A fixed pool reuses a limited number of threads to run many tasks.
- You submit tasks; the pool queues them internally and executes when threads are available.
- **Why it matters**: prevents “1 thread per request/job” explosion.
- **Pitfalls**: blocking inside workers (sleep, I/O) reduces throughput; always shut it down.

### `BlockingQueue` (producer–consumer)

- Producers put work; consumers take work.
- `take()` blocks efficiently (no busy-wait).
- Bounded queues create **backpressure**.
- **Pitfalls**: unbounded queues can OOM; ignoring “queue full” cases causes silent data loss.

### Retry/backoff

- Retry is a policy decision: “try again later” after transient failures.
- Exponential backoff increases delay to reduce load during repeated failures.
- **Pitfalls**: retry storms; infinite retries; retrying non-idempotent actions can cause duplicates.

### Thread safety basics (race conditions)

- If multiple threads read/write shared state, you need:
  - atomic operations (`AtomicLong/AtomicInteger`) for counters
  - synchronization/locks for multi-field invariants (`synchronized` in `JobState`)
  - thread-safe collections (`ConcurrentHashMap`)
- **Pitfalls**: “it works on my machine” concurrency bugs are timing dependent.

### How Spring Boot integrates

- Spring Boot handles:
  - HTTP server + JSON mapping + validation
  - wiring beans (controller → service → scheduler engine)
  - lifecycle hooks (start scheduler at boot, stop at shutdown)
- Core concurrency is still plain Java inside `scheduler/`, `queue/`, `retry/`.

---

## Suggested interview narrative (30 seconds)

“The API enqueues jobs into a bounded `BlockingQueue`. A dispatcher thread consumes from the queue and submits work to a fixed `ExecutorService` pool. Each job updates its state in a thread-safe in-memory store. Failures trigger retries scheduled via a `ScheduledExecutorService` using exponential backoff, and once max attempts are reached the job is dead-lettered. Metrics are updated with atomics to avoid lost increments.”

