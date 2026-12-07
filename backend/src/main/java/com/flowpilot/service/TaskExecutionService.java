package com.flowpilot.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.flowpilot.model.TaskType;
import com.flowpilot.model.Workflow;
import com.flowpilot.model.WorkflowTask;
import com.flowpilot.service.RedisWorkflowLockService.LockHandle;
import com.flowpilot.service.WorkflowExecutionPersistenceService.ExecutionPlan;
import com.flowpilot.service.WorkflowExecutionPersistenceService.TaskCommand;

@Service
public class TaskExecutionService {

    private static final Logger log =
            LoggerFactory.getLogger(TaskExecutionService.class);

    private final WorkflowExecutionPersistenceService persistenceService;
    private final List<TaskExecutor> taskExecutors;
    private final Executor workflowTaskExecutor;
    private final RedisWorkflowLockService lockService;
    private final MeterRegistry metrics;
    private final long retryBaseDelayMs;
    private final long retryMaxDelayMs;

    public TaskExecutionService(
            WorkflowExecutionPersistenceService persistenceService,
            List<TaskExecutor> taskExecutors,
            @Qualifier("workflowTaskExecutor")
            Executor workflowTaskExecutor,
            RedisWorkflowLockService lockService,
            MeterRegistry metrics,
            @Value("${flowpilot.retry.base-delay-ms:500}") long retryBaseDelayMs,
            @Value("${flowpilot.retry.max-delay-ms:10000}") long retryMaxDelayMs) {

        this.persistenceService = persistenceService;
        this.taskExecutors = taskExecutors;
        this.workflowTaskExecutor = workflowTaskExecutor;
        this.lockService = lockService;
        this.metrics = metrics;
        this.retryBaseDelayMs = retryBaseDelayMs;
        this.retryMaxDelayMs = retryMaxDelayMs;
    }

    // ---------------------------------------------------------
    // SYNCHRONOUS WORKFLOW EXECUTION
    // ---------------------------------------------------------

    public Workflow executeWorkflow(
            Long workflowId,
            Long workspaceId) {

        LockHandle lock =
                lockService.acquire(workspaceId, workflowId);

        try {

            ExecutionPlan plan =
                    persistenceService.prepare(
                            workflowId,
                            workspaceId
                    );

            executePlan(plan);

            return persistenceService.getWorkflowResult(
                    workflowId,
                    workspaceId
            );

        } finally {
            lockService.release(lock);
        }
    }

    // ---------------------------------------------------------
    // KAFKA QUEUED WORKFLOW EXECUTION
    // ---------------------------------------------------------

    public void executeQueuedWorkflow(
            Long executionId,
            Long workflowId,
            Long workspaceId) {

        LockHandle lock =
                lockService.acquire(workspaceId, workflowId);

        try {

            ExecutionPlan plan =
                    persistenceService.startQueuedExecution(
                            executionId,
                            workflowId,
                            workspaceId
                    );

            if (plan == null) {
                return;
            }

            executePlan(plan);

        } finally {
            lockService.release(lock);
        }
    }

    // ---------------------------------------------------------
    // EXECUTE DAG LEVELS
    // ---------------------------------------------------------

    /**
     * Dependency-driven scheduling: a task starts the moment all of its own
     * dependencies have completed, instead of waiting for every task in the
     * previous DAG level. On the first permanent failure no new tasks are
     * started; tasks already running finish, everything else is SKIPPED.
     *
     * All database writes happen on this coordinating thread; worker threads
     * only run task executors.
     */
    private void executePlan(ExecutionPlan plan) {

        Long workflowId = plan.workflowId();
        Long workspaceId = plan.workspaceId();
        Timer.Sample workflowTimer = Timer.start(metrics);

        Map<String, TaskCommand> commands = new HashMap<>();
        for (List<TaskCommand> level : plan.levels()) {
            for (TaskCommand command : level) {
                commands.put(command.taskKey(), command);
            }
        }

        Map<String, Integer> waitingOn = new HashMap<>();
        Map<String, List<String>> dependents = new HashMap<>();
        for (String key : commands.keySet()) {
            Set<String> parents = plan.dependencies().getOrDefault(key, Set.of());
            waitingOn.put(key, parents.size());
            for (String parent : parents) {
                dependents.computeIfAbsent(parent, k -> new ArrayList<>()).add(key);
            }
        }

        BlockingQueue<TaskOutcome> finished = new LinkedBlockingQueue<>();
        int running = 0;
        boolean failed = false;
        String workflowError = null;

        List<TaskCommand> roots = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : waitingOn.entrySet()) {
            if (entry.getValue() == 0) {
                roots.add(commands.get(entry.getKey()));
            }
        }
        roots.forEach(command -> submit(command, finished));
        running += roots.size();
        markRunning(plan, roots);

        while (running > 0) {
            TaskOutcome outcome;
            try {
                outcome = finished.take();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Workflow execution interrupted.", interrupted);
            }
            running--;

            TaskCommand command = outcome.command();
            TaskResult result = outcome.result();

            if (!result.success() && !failed) {
                failed = true;
                workflowError = result.errorMessage();
            }

            // Start newly unblocked tasks *before* touching the database, so
            // persistence latency never sits on the workflow's critical path.
            List<TaskCommand> ready = new ArrayList<>();
            if (result.success() && !failed) {
                for (String child : dependents.getOrDefault(command.taskKey(), List.of())) {
                    if (waitingOn.merge(child, -1, Integer::sum) == 0) {
                        ready.add(commands.get(child));
                    }
                }
            }
            ready.forEach(next -> submit(next, finished));
            running += ready.size();

            persistenceService.recordResult(
                    workflowId,
                    workspaceId,
                    plan.executionId(),
                    command,
                    result.retryCount(),
                    result.success(),
                    result.output(),
                    result.errorMessage()
            );
            markRunning(plan, ready);
        }

        if (failed) {
            persistenceService.markRemainingTasksSkipped(
                    workflowId,
                    workspaceId,
                    plan.executionId()
            );
        }

        persistenceService.finish(
                workflowId,
                workspaceId,
                plan.executionId(),
                !failed,
                workflowError
        );

        String status = failed ? "failed" : "completed";
        workflowTimer.stop(metrics.timer("flowpilot.workflow.duration", "status", status));
        metrics.counter("flowpilot.workflow.executions", "status", status).increment();
    }

    private void submit(TaskCommand command, BlockingQueue<TaskOutcome> finished) {
        CompletableFuture
                .supplyAsync(() -> executeWithRetries(command), workflowTaskExecutor)
                .whenComplete((result, error) -> finished.add(new TaskOutcome(
                        command,
                        result != null
                                ? result
                                : new TaskResult(false, 0, String.valueOf(error), null))));
    }

    private void markRunning(ExecutionPlan plan, List<TaskCommand> started) {
        if (!started.isEmpty()) {
            persistenceService.markLevelRunning(
                    plan.workflowId(),
                    plan.workspaceId(),
                    plan.executionId(),
                    started
            );
        }
    }

    /** Exponential backoff with "equal jitter": delay in [d/2, d], d = base * 2^(attempt-1). */
    public long retryDelayMs(int attempt) {
        if (retryBaseDelayMs <= 0) {
            return 0;
        }
        long exponential = retryBaseDelayMs << Math.min(attempt - 1, 20);
        long capped = Math.min(retryMaxDelayMs, exponential);
        long half = capped / 2;
        return half + ThreadLocalRandom.current().nextLong(capped - half + 1);
    }

    private record TaskOutcome(TaskCommand command, TaskResult result) {
    }

    // ---------------------------------------------------------
    // TASK EXECUTION WITH RETRIES
    // ---------------------------------------------------------

    private TaskResult executeWithRetries(TaskCommand command) {
        String type = command.type() == null ? "SIMULATED" : command.type().name();
        Timer.Sample sample = Timer.start(metrics);
        TaskResult result = attemptWithRetries(command);
        sample.stop(metrics.timer("flowpilot.task.duration",
                "type", type, "status", result.success() ? "completed" : "failed"));
        return result;
    }

    private TaskResult attemptWithRetries(TaskCommand command) {

        int retries = 0;
        int maxAttempts = command.maxRetries() + 1;

        String errorMessage = null;

        TaskType type = command.type() == null
                ? TaskType.SIMULATED
                : command.type();

        while (retries <= command.maxRetries()) {

            int attempt = retries + 1;

            try {

                WorkflowTask task = new WorkflowTask();

                task.setTaskKey(command.taskKey());
                task.setName(command.name());
                task.setDescription(command.description());
                task.setMaxRetries(command.maxRetries());

                task.setType(type);
                task.setConfig(command.config());

                // Select the correct executor.
                TaskExecutor executor = taskExecutors.stream()
                        .filter(candidate ->
                                candidate.supports(type))
                        .findFirst()
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "No executor registered for task type: "
                                                + type
                                )
                        );

                // Execute and capture output.
                String output = executor.execute(task);

                if (retries > 0) {

                    log.info(
                            "Task {} (type {}) succeeded on attempt {}/{} after {} retries.",
                            command.taskKey(),
                            type,
                            attempt,
                            maxAttempts,
                            retries
                    );
                }

                return new TaskResult(
                        true,
                        retries,
                        null,
                        output
                );

            } catch (Exception exception) {

                errorMessage = exception.getMessage() != null
                        ? exception.getMessage()
                        : "Task execution failed.";

                log.warn(
                        "Task {} (type {}) failed on attempt {}/{}. Exception: {}",
                        command.taskKey(),
                        type,
                        attempt,
                        maxAttempts,
                        exception.getClass().getSimpleName()
                );

                retries++;

                metrics.counter("flowpilot.task.failed.attempts", "type", type.name()).increment();

                if (retries <= command.maxRetries()) {
                    metrics.counter("flowpilot.task.retries", "type", type.name()).increment();
                    try {
                        TimeUnit.MILLISECONDS.sleep(retryDelayMs(retries));
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        log.error(
                "Task {} (type {}) failed after {} attempts.",
                command.taskKey(),
                type,
                maxAttempts
        );

        return new TaskResult(
                false,
                retries - 1,
                errorMessage,
                null
        );
    }

    // ---------------------------------------------------------
    // TASK RESULT
    // ---------------------------------------------------------

    private record TaskResult(
            boolean success,
            int retryCount,
            String errorMessage,
            String output) {
    }
}