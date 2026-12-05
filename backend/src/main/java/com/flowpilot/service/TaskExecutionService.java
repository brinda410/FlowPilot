package com.flowpilot.service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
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

    public TaskExecutionService(
            WorkflowExecutionPersistenceService persistenceService,
            List<TaskExecutor> taskExecutors,
            @Qualifier("workflowTaskExecutor")
            Executor workflowTaskExecutor,
            RedisWorkflowLockService lockService) {

        this.persistenceService = persistenceService;
        this.taskExecutors = taskExecutors;
        this.workflowTaskExecutor = workflowTaskExecutor;
        this.lockService = lockService;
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

    private void executePlan(ExecutionPlan plan) {

        Long workflowId = plan.workflowId();
        Long workspaceId = plan.workspaceId();

        boolean failed = false;
        String workflowError = null;

        for (List<TaskCommand> level : plan.levels()) {

            if (failed) {
                break;
            }

            persistenceService.markLevelRunning(
                    workflowId,
                    workspaceId,
                    plan.executionId(),
                    level
            );

            // Execute independent tasks concurrently.
            List<CompletableFuture<TaskResult>> futures =
                    level.stream()
                            .map(command ->
                                    CompletableFuture.supplyAsync(
                                            () -> executeWithRetries(command),
                                            workflowTaskExecutor
                                    )
                            )
                            .toList();

            List<TaskResult> results =
                    futures.stream()
                            .map(CompletableFuture::join)
                            .toList();

            // Persist every task result.
            for (int i = 0; i < level.size(); i++) {

                TaskCommand command = level.get(i);
                TaskResult result = results.get(i);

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

                if (!result.success()) {

                    failed = true;

                    if (workflowError == null) {
                        workflowError = result.errorMessage();
                    }
                }
            }
        }

        // Skip tasks whose dependencies could not complete.
        if (failed) {

            persistenceService.markRemainingTasksSkipped(
                    workflowId,
                    workspaceId,
                    plan.executionId()
            );
        }

        // Finalize workflow execution.
        persistenceService.finish(
                workflowId,
                workspaceId,
                plan.executionId(),
                !failed,
                workflowError
        );
    }

    // ---------------------------------------------------------
    // TASK EXECUTION WITH RETRIES
    // ---------------------------------------------------------

    private TaskResult executeWithRetries(TaskCommand command) {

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