package com.flowpilot.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.NoSuchElementException;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flowpilot.model.OutboxEvent;
import com.flowpilot.model.TaskExecution;
import com.flowpilot.model.TaskStatus;
import com.flowpilot.model.TaskType;
import com.flowpilot.model.Workflow;
import com.flowpilot.model.WorkflowExecution;
import com.flowpilot.model.WorkflowStatus;
import com.flowpilot.model.WorkflowTask;
import com.flowpilot.repository.OutboxEventRepository;
import com.flowpilot.repository.WorkflowExecutionRepository;
import com.flowpilot.repository.WorkflowRepository;

@Service
public class WorkflowExecutionPersistenceService {

    private final WorkflowRepository workflowRepository;
    private final WorkflowExecutionRepository executionRepository;
    private final OutboxEventRepository outboxRepository;
    private final DagExecutionService dagExecutionService;

    public WorkflowExecutionPersistenceService(
            WorkflowRepository workflowRepository,
            WorkflowExecutionRepository executionRepository,
            OutboxEventRepository outboxRepository,
            DagExecutionService dagExecutionService) {

        this.workflowRepository = workflowRepository;
        this.executionRepository = executionRepository;
        this.outboxRepository = outboxRepository;
        this.dagExecutionService = dagExecutionService;
    }

    // ---------------------------------------------------------
    // CREATE QUEUED EXECUTION + OUTBOX EVENT
    // ---------------------------------------------------------

    @Transactional
    public ExecutionPlan enqueue(Long workflowId, Long workspaceId) {

        Workflow workflow = getWorkflow(workflowId, workspaceId);

        if (workflow.getStatus() == WorkflowStatus.RUNNING
                || workflow.getStatus() == WorkflowStatus.QUEUED) {
            throw new IllegalStateException(
                    "This workflow already has an active execution.");
        }

        if (workflow.getStatus() == WorkflowStatus.COMPLETED) {
            throw new IllegalStateException(
                    "This workflow has already been completed.");
        }

        List<List<WorkflowTask>> levels =
                dagExecutionService.resolveExecutionLevels(
                        workflow.getTasks());

        WorkflowExecution execution = new WorkflowExecution(workflow);
        execution.setStatus(WorkflowStatus.QUEUED);

        List<List<TaskCommand>> commandLevels = new ArrayList<>();

        for (List<WorkflowTask> level : levels) {

            List<TaskCommand> commands = new ArrayList<>();

            for (WorkflowTask task : level) {

                resetWorkflowTask(task);

                TaskExecution snapshot = createSnapshot(task);

                execution.addTaskExecution(snapshot);

                commands.add(toCommand(snapshot));
            }

            commandLevels.add(List.copyOf(commands));
        }

        workflow.setStatus(WorkflowStatus.QUEUED);

        execution = executionRepository.saveAndFlush(execution);
        workflowRepository.save(workflow);

        String payload = String.format(
                "{\"executionId\":%d,\"workflowId\":%d,\"workspaceId\":%d}",
                execution.getId(),
                workflow.getId(),
                workspaceId
        );

        outboxRepository.save(
                new OutboxEvent(
                        "WORKFLOW_EXECUTION",
                        execution.getId().toString(),
                        "WORKFLOW_EXECUTION_REQUESTED",
                        payload
                )
        );

        return new ExecutionPlan(
                workflow.getId(),
                workspaceId,
                execution.getId(),
                List.copyOf(commandLevels),
                dependencyMap(workflow)
        );
    }

    // ---------------------------------------------------------
    // START EXISTING QUEUED EXECUTION FROM KAFKA
    // ---------------------------------------------------------

    @Transactional
    public ExecutionPlan startQueuedExecution(
            Long executionId,
            Long workflowId,
            Long workspaceId) {

        Workflow workflow = getWorkflow(workflowId, workspaceId);

        WorkflowExecution execution = executionRepository
                .findByIdAndWorkflowWorkspaceId(
                        executionId,
                        workspaceId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Execution not found in this workspace."));

        if (!execution.getWorkflow().getId().equals(workflowId)) {
            throw new IllegalStateException(
                    "Execution does not belong to the supplied workflow.");
        }

        // Protect against duplicate Kafka delivery.
        if (execution.getStatus() != WorkflowStatus.QUEUED) {
            return null;
        }

        if (workflow.getStatus() != WorkflowStatus.QUEUED) {
            return null;
        }

        // The status check above is a fast path only: two concurrent
        // deliveries can both read QUEUED. The conditional UPDATE is the
        // real guard, because the database lets exactly one of them win.
        if (executionRepository.claimQueued(executionId) == 0) {
            return null;
        }

        // Reconstruct commands exclusively from durable snapshots.
        Map<String, TaskExecution> snapshots =
                execution.getTaskExecutions()
                        .stream()
                        .collect(Collectors.toMap(
                                TaskExecution::getTaskKey,
                                Function.identity()
                        ));

        List<List<WorkflowTask>> levels =
                dagExecutionService.resolveExecutionLevels(
                        workflow.getTasks());

        List<List<TaskCommand>> commandLevels = new ArrayList<>();

        for (List<WorkflowTask> level : levels) {

            List<TaskCommand> commands = new ArrayList<>();

            for (WorkflowTask task : level) {

                TaskExecution snapshot =
                        snapshots.get(task.getTaskKey());

                if (snapshot == null) {
                    throw new IllegalStateException(
                            "Execution snapshot missing for task: "
                                    + task.getTaskKey());
                }

                commands.add(toCommand(snapshot));
            }

            commandLevels.add(List.copyOf(commands));
        }

        execution.setStatus(WorkflowStatus.RUNNING);
        workflow.setStatus(WorkflowStatus.RUNNING);

        executionRepository.save(execution);
        workflowRepository.save(workflow);

        return new ExecutionPlan(
                workflowId,
                workspaceId,
                executionId,
                List.copyOf(commandLevels),
                dependencyMap(workflow)
        );
    }

    // ---------------------------------------------------------
    // LEGACY SYNCHRONOUS EXECUTION PREPARATION
    // ---------------------------------------------------------

    @Transactional
    public ExecutionPlan prepare(Long workflowId, Long workspaceId) {

        Workflow workflow = getWorkflow(workflowId, workspaceId);

        if (workflow.getStatus() == WorkflowStatus.RUNNING
                || workflow.getStatus() == WorkflowStatus.QUEUED) {
            throw new IllegalStateException(
                    "Workflow already has an active execution.");
        }

        if (workflow.getStatus() == WorkflowStatus.COMPLETED) {
            throw new IllegalStateException(
                    "Workflow has already been completed.");
        }

        List<List<WorkflowTask>> levels =
                dagExecutionService.resolveExecutionLevels(
                        workflow.getTasks());

        WorkflowExecution execution = new WorkflowExecution(workflow);
        execution.setStatus(WorkflowStatus.RUNNING);

        List<List<TaskCommand>> commandLevels = new ArrayList<>();

        for (List<WorkflowTask> level : levels) {

            List<TaskCommand> commands = new ArrayList<>();

            for (WorkflowTask task : level) {

                resetWorkflowTask(task);

                TaskExecution snapshot = createSnapshot(task);

                execution.addTaskExecution(snapshot);

                commands.add(toCommand(snapshot));
            }

            commandLevels.add(List.copyOf(commands));
        }

        workflow.setStatus(WorkflowStatus.RUNNING);

        execution = executionRepository.saveAndFlush(execution);
        workflowRepository.save(workflow);

        return new ExecutionPlan(
                workflow.getId(),
                workspaceId,
                execution.getId(),
                List.copyOf(commandLevels),
                dependencyMap(workflow)
        );
    }

    // ---------------------------------------------------------
    // MARK TASK LEVEL RUNNING
    // ---------------------------------------------------------

    @Transactional
    public void markLevelRunning(
            Long workflowId,
            Long workspaceId,
            Long executionId,
            List<TaskCommand> commands) {

        Workflow workflow = getWorkflow(workflowId, workspaceId);

        WorkflowExecution execution =
                getExecution(executionId, workflowId, workspaceId);

        LocalDateTime now = LocalDateTime.now();

        for (TaskCommand command : commands) {

            WorkflowTask task =
                    findWorkflowTask(workflow, command.taskKey());

            TaskExecution taskExecution =
                    findTaskExecution(execution, command.taskKey());

            task.setStatus(TaskStatus.RUNNING);
            task.setStartedAt(now);

            taskExecution.setStatus(TaskStatus.RUNNING);
            taskExecution.setStartedAt(now);
        }
    }

    // ---------------------------------------------------------
    // RECORD TASK RESULT
    // ---------------------------------------------------------

    @Transactional
    public void recordResult(
            Long workflowId,
            Long workspaceId,
            Long executionId,
            TaskCommand command,
            int retryCount,
            boolean success,
            String output,
            String errorMessage) {

        Workflow workflow = getWorkflow(workflowId, workspaceId);

        WorkflowExecution execution =
                getExecution(executionId, workflowId, workspaceId);

        WorkflowTask task =
                findWorkflowTask(workflow, command.taskKey());

        TaskExecution taskExecution =
                findTaskExecution(execution, command.taskKey());

        LocalDateTime now = LocalDateTime.now();

        TaskStatus status =
                success ? TaskStatus.COMPLETED : TaskStatus.FAILED;

        task.setStatus(status);
        task.setRetryCount(retryCount);
        task.setCompletedAt(now);
        task.setErrorMessage(errorMessage);

        taskExecution.setStatus(status);
        taskExecution.setRetryCount(retryCount);
        taskExecution.setCompletedAt(now);
        taskExecution.setOutput(output);
        taskExecution.setErrorMessage(errorMessage);
    }

    // ---------------------------------------------------------
    // SKIP REMAINING TASKS
    // ---------------------------------------------------------

    @Transactional
    public void markRemainingTasksSkipped(
            Long workflowId,
            Long workspaceId,
            Long executionId) {

        Workflow workflow = getWorkflow(workflowId, workspaceId);

        WorkflowExecution execution =
                getExecution(executionId, workflowId, workspaceId);

        for (WorkflowTask task : workflow.getTasks()) {

            if (task.getStatus() == TaskStatus.PENDING) {

                task.setStatus(TaskStatus.SKIPPED);

                findTaskExecution(
                        execution,
                        task.getTaskKey()
                ).setStatus(TaskStatus.SKIPPED);
            }
        }
    }

    // ---------------------------------------------------------
    // FINISH EXECUTION
    // ---------------------------------------------------------

    @Transactional
    public void finish(
            Long workflowId,
            Long workspaceId,
            Long executionId,
            boolean success,
            String errorMessage) {

        Workflow workflow = getWorkflow(workflowId, workspaceId);

        WorkflowExecution execution =
                getExecution(executionId, workflowId, workspaceId);

        LocalDateTime now = LocalDateTime.now();

        WorkflowStatus finalStatus =
                success
                        ? WorkflowStatus.COMPLETED
                        : WorkflowStatus.FAILED;

        workflow.setStatus(finalStatus);

        execution.setStatus(finalStatus);
        execution.setErrorMessage(errorMessage);
        execution.setCompletedAt(now);
    }

    // ---------------------------------------------------------
    // GET WORKFLOW RESULT
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public Workflow getWorkflowResult(
            Long workflowId,
            Long workspaceId) {

        return getWorkflow(workflowId, workspaceId);
    }

    // ---------------------------------------------------------
    // SNAPSHOT HELPERS
    // ---------------------------------------------------------

    private TaskExecution createSnapshot(WorkflowTask task) {

        return new TaskExecution(
                task.getTaskKey(),
                task.getName(),
                task.getDescription(),
                task.getType(),
                task.getConfig(),
                task.getMaxRetries()
        );
    }

    private TaskCommand toCommand(TaskExecution snapshot) {

        return new TaskCommand(
                snapshot.getTaskKey(),
                snapshot.getTaskName(),
                snapshot.getTaskDescription(),
                snapshot.getMaxRetries(),
                snapshot.getType(),
                snapshot.getConfig()
        );
    }

    // ---------------------------------------------------------
    // PRIVATE HELPERS
    // ---------------------------------------------------------

    private void resetWorkflowTask(WorkflowTask task) {

        task.setStatus(TaskStatus.PENDING);
        task.setRetryCount(0);
        task.setErrorMessage(null);
        task.setStartedAt(null);
        task.setCompletedAt(null);
    }

    private Workflow getWorkflow(
            Long workflowId,
            Long workspaceId) {

        return workflowRepository
                .findByIdAndWorkspaceIdAndDeletedAtIsNull(
                        workflowId,
                        workspaceId
                )
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Workflow not found."));
    }

    private WorkflowExecution getExecution(
            Long executionId,
            Long workflowId,
            Long workspaceId) {

        WorkflowExecution execution = executionRepository
                .findByIdAndWorkflowWorkspaceId(
                        executionId,
                        workspaceId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Execution not found."));

        if (!execution.getWorkflow().getId().equals(workflowId)) {
            throw new IllegalStateException(
                    "Execution does not belong to this workflow.");
        }

        return execution;
    }

    private WorkflowTask findWorkflowTask(
            Workflow workflow,
            String taskKey) {

        return workflow.getTasks().stream()
                .filter(task -> task.getTaskKey().equals(taskKey))
                .findFirst()
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Workflow task not found."));
    }

    private TaskExecution findTaskExecution(
            WorkflowExecution execution,
            String taskKey) {

        return execution.getTaskExecutions().stream()
                .filter(task -> task.getTaskKey().equals(taskKey))
                .findFirst()
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Task execution not found."));
    }

    // ---------------------------------------------------------
    // RECORDS
    // ---------------------------------------------------------

    public record TaskCommand(
            String taskKey,
            String name,
            String description,
            int maxRetries,
            TaskType type,
            String config) {
    }

    public record ExecutionPlan(
            Long workflowId,
            Long workspaceId,
            Long executionId,
            List<List<TaskCommand>> levels,
            Map<String, Set<String>> dependencies) {
    }

    // taskKey -> keys of the tasks it depends on (within this workflow).
    private static Map<String, Set<String>> dependencyMap(Workflow workflow) {
        Map<String, Set<String>> map = new java.util.HashMap<>();
        for (WorkflowTask task : workflow.getTasks()) {
            Set<String> parents = new java.util.HashSet<>();
            for (WorkflowTask dependency : task.getDependencies()) {
                parents.add(dependency.getTaskKey());
            }
            map.put(task.getTaskKey(), Set.copyOf(parents));
        }
        return Map.copyOf(map);
    }
}